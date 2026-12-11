# 01 — Wprowadzenie do programowania wielowątkowego

## Cel modułu

Zrozumienie **po co** istnieje wielowątkowość, kiedy stosować wątki, a kiedy alternatywy. Pierwsza obserwacja korzyści z równoległości i kosztów, które za nią płacimy.

---

## 1. Problem: procesor czeka

Nowoczesne procesory mają wiele rdzeni (4, 8, 16, 32...). Program sekwencyjny używa tylko **jednego**. Reszta marnuje się na bezczynność.

Dodatkowo: operacje I/O (sieć, dysk, baza danych) trwają setki ms — procesor mógłby w tym czasie robić inne rzeczy.

```java
// Program sekwencyjny — jeden rdzeń, reszta bezczynna
long start = System.currentTimeMillis();
long r1 = heavyWork(0, N/2);            // ~500ms
long r2 = heavyWork(N/2, N);            // ~500ms (po r1!)
System.out.println("Czas: " + (System.currentTimeMillis() - start) + "ms");
// Czas: ~1000ms
```

---

## 2. Rozwiązanie: wątki

![Sekwencyjne vs równoległe](diagrams/threading_intro.png)

```java
// Program wielowątkowy — dwa rdzenie jednocześnie
long[] results = new long[2];
Thread t1 = new Thread(() -> results[0] = heavyWork(0, N/2));
Thread t2 = new Thread(() -> results[1] = heavyWork(N/2, N));

t1.start(); t2.start();
t1.join();  t2.join();

System.out.println("Czas: ~500ms zamiast ~1000ms");
// Przyspieszenie ~2× na 2 rdzeniach (prawo Amdahla)
```

---

## 3. Geneza wielowątkowości

Wczesne systemy wielozadaniowe przełączały procesor między niezależnymi **procesami**.
Pozwalało to wykonywać inną pracę, gdy jeden program czekał np. na dysk. Procesy
mają osobne przestrzenie adresowe, dlatego wymiana danych wymaga mechanizmów
komunikacji międzyprocesowej (IPC).

**Wątki** umożliwiły podział pracy również wewnątrz jednego procesu. Współdzielą
jego pamięć, więc łatwiej przekazać im dostęp do tych samych obiektów. Ceną jest
konieczność ochrony współdzielonego stanu przed niekontrolowaną zmianą.

```text
Proces A                         Proces B
┌───────────────────────┐        ┌─────────────────┐
│ wspólna pamięć A      │  IPC   │ własna pamięć B │
│   ↕             ↕     │ <----> │                 │
│ wątek 1      wątek 2  │        │    wątek 1      │
└───────────────────────┘        └─────────────────┘
```

Współbieżność nie wymaga wielu rdzeni: jeden rdzeń może przeplatać wykonanie
zadań. **Równoległość** oznacza, że zadania rzeczywiście wykonują się
jednocześnie, np. na różnych rdzeniach.

| Era | Mechanizm | Charakterystyka |
|-----|-----------|-----------------|
| Od lat 60. | Procesy i wielozadaniowość | Izolacja i komunikacja przez IPC |
| Lata 90. | POSIX Threads (pthreads) | Ustandaryzowane API wątków współdzielących pamięć |
| Java 1.0 (1996) | `java.lang.Thread` | Tworzenie i kontrolowanie wątków z poziomu Javy |
| Java 5 (2004) | `java.util.concurrent` | Zadania, wyniki, kolejki i blokady wyższego poziomu |
| Java 8 (2014) | `CompletableFuture`, strumienie równoległe | Łączenie zadań asynchronicznych i równoległe przetwarzanie danych |
| Java 21 (2023) | Wątki wirtualne | Wiele wątków Javy obsługiwanych przez mniejszą liczbę wątków platformowych |

Ewolucja przesuwa uwagę z ręcznego zarządzania pojedynczym wątkiem na opisanie
**zadania** oraz bezpieczne zarządzanie jego wynikiem i cyklem życia.

---

## 4. Po co wielowątkowość?

### Zadania obliczeniowe i operacje I/O

- **CPU-bound**: większość czasu zajmują obliczenia, np. obróbka obrazu.
  Podzielenie niezależnych fragmentów pracy między rdzenie może skrócić czas
  wykonania. Nadmiar wątków obliczeniowych nie tworzy dodatkowych rdzeni.
- **I/O-bound**: zadanie często czeka np. na odpowiedź serwera lub odczyt pliku.
  W czasie oczekiwania inne zadania mogą wykonywać pracę. Nie przyspiesza to
  samej sieci, ale pozwala obsłużyć więcej operacji w nakładającym się czasie.

```text
Czas ──────────────────────────────────────────────>
Sekwencyjnie:  [żądanie A ... oczekiwanie ... wynik A][żądanie B ... wynik B]
Współbieżnie:  [żądanie A ... oczekiwanie ... wynik A]
                    [żądanie B ... oczekiwanie ... wynik B]
```

Przykładowo aplikacja może rozpocząć dwa niezależne pobrania danych, zamiast
czekać na koniec pierwszego przed rozpoczęciem drugiego. W interfejsie
graficznym długie zadanie wykonane poza wątkiem UI pozwala temu wątkowi nadal
obsługiwać kliknięcia i odświeżanie; aktualizacje widoków należy przekazywać
z powrotem do wątku UI zgodnie z zasadami danej biblioteki.

W serwerze HTTP żądanie można potraktować jako osobne zadanie, ale sposób
przydziału wątków zależy od architektury serwera. Wielowątkowość pomaga także
wtedy, gdy ważna jest **responsywność** lub liczba obsługiwanych zadań,
niekoniecznie czas pojedynczej operacji.

---

## 5. Cena wielowątkowości

```java
// Koszty, które płacimy za równoległość:
// 1. Trudność poprawności — race condition, deadlock
int[] counter = {0};
Thread a = new Thread(() -> { for(int i=0;i<100_000;i++) counter[0]++; });
Thread b = new Thread(() -> { for(int i=0;i<100_000;i++) counter[0]++; });
a.start(); b.start(); a.join(); b.join();
// Możliwy wynik: np. 143_291 zamiast 200_000 (race condition)

// 2. Trudność debugowania — problemy niereprodukowalne
// 3. Koszt tworzenia wątków i przełączania między nimi
// 4. Koszt synchronizacji i oczekiwania na dostęp do danych
```

`counter[0]++` nie jest jedną niepodzielną operacją: obejmuje odczyt, obliczenie
i zapis. Dwa wątki mogą odczytać tę samą wartość i zapisać ten sam wynik:

```text
Stan początkowy: counter = 0
Wątek A: odczyt 0 ── oblicz 1 ───────── zapis 1
Wątek B:             odczyt 0 ─ oblicz 1 ────── zapis 1
Stan końcowy: 1 zamiast 2 — jedna aktualizacja została utracona.
```

`join()` zapewnia oczekiwanie na zakończenie wątków, ale nie czyni ich
jednoczesnych inkrementacji atomowymi. Wynik może być poprawny w danym
uruchomieniu, mimo że kod nadal jest błędny. Licznik można chronić przez
`synchronized` lub zastąpić go `AtomicInteger`; szczegóły są w
[`_08_synchronizacja`](../_08_synchronizacja/README.md).

Inne koszty to trudniejsze odtwarzanie błędów, zużycie pamięci i ryzyko
**zakleszczenia**, gdy wątki wzajemnie czekają na zasoby. Synchronizacja
poprawia bezpieczeństwo, ale rywalizacja o blokadę może ograniczyć
przyspieszenie. Dlatego warto ograniczać współdzielony stan i mierzyć efekty
na rzeczywistym obciążeniu.

---

## 6. Alternatywy dla "surowych" wątków

Ręczne tworzenie `Thread` jest użyteczne do nauki, ale przy wielu zadaniach
trzeba samodzielnie zarządzać ich uruchomieniem, wynikami i zakończeniem.
Biblioteki Javy oferują wyższy poziom abstrakcji:

| Mechanizm | Co opisuje | Przydatny, gdy |
|-----------|------------|----------------|
| `ExecutorService` | Przyjmuje zadania i zarządza ich wykonywaniem | Potrzebujesz kontrolować liczbę pracowników i cykl życia wykonawcy |
| `Future<T>` | Uchwyt do wyniku lub błędu zadania | Chcesz później zaczekać na wynik `Callable<T>` |
| `CompletableFuture<T>` | Wynik, do którego można dołączać kolejne etapy | Łączysz zależne operacje i obsługę błędów |
| Wątki wirtualne | Lekki rodzaj wątków Javy, nie osobny model zadania | Masz wiele współbieżnych zadań często oczekujących na I/O |

```java
// Java 21: executor zamyka się po wyjściu z bloku.
try (var pool = Executors.newFixedThreadPool(4)) {
    Future<Long> wynik = pool.submit(() -> heavyWork(0, N)); // Callable<Long>
    System.out.println(wynik.get()); // czeka; błąd zadania zgłasza jako ExecutionException
}
```

`Runnable` opisuje zadanie bez zwracanej wartości, a `Callable<T>` może
zwrócić wynik i zgłosić wyjątek. `get()` blokuje wątek wywołujący, dopóki
wynik nie będzie dostępny; może też zgłosić `InterruptedException`.
Przy przerwaniu przekaż wyjątek dalej albo przywróć status przerwania i zakończ
zadanie.

```java
// Łańcuch operacji; nazwy metod oznaczają przykładowe operacje aplikacji.
CompletableFuture<Void> zapis = CompletableFuture
    .supplyAsync(() -> fetchFromDB())
    .thenApply(data -> transform(data))
    .thenAccept(result -> save(result));
zapis.join(); // czeka na zakończenie; błąd zgłasza jako CompletionException
```

```java
// Każde zadanie otrzymuje osobny wątek wirtualny.
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int i = 0; i < 100_000; i++) {
        final int requestId = i;
        executor.submit(() -> handleRequest(requestId));
    }
}
```

Zamknięcie executora czeka na zakończenie zadań, ale samo w sobie nie zgłasza
ich wyjątków: aby je zaobserwować, trzeba np. zachować zwrócone `Future` i
wywołać `get()`. Duża liczba wątków wirtualnych nadal zużywa pamięć i inne
zasoby, np. połączenia z bazą. Nie przyspieszają też obliczeń ponad możliwości
dostępnych rdzeni; w Javie 21 niektóre operacje, m.in. blokowanie wewnątrz
`synchronized`, mogą przypiąć wątek wirtualny do platformowego.

---

## 7. Prawo Amdahla — granica przyspieszenia

Prawo Amdahla szacuje maksymalne przyspieszenie **tej samej pracy**, gdy tylko
część jej czasu można zrównoleglić. Nie liczymy procentu linii kodu, lecz
udział czasu wykonania na jednym rdzeniu.

```text
Przyspieszenie = czas sekwencyjny / czas równoległy
               = 1 / (s + (1 - s) / N)

s — udział czasu, którego nie da się zrównoleglić
N — liczba rdzeni wykonujących część równoległą
```

Przykład: zadanie trwa 100 s na jednym rdzeniu, z czego 20 s to część
sekwencyjna, a 80 s można idealnie podzielić na osiem rdzeni.

```text
1 rdzeń:   [ sekwencyjnie 20 s ][ równoleglona część 80 s ] = 100 s
8 rdzeni:  [ sekwencyjnie 20 s ][ 80 s / 8 = 10 s       ] =  30 s

Przyspieszenie = 100 / 30 ≈ 3,33×
```

Choć używamy ośmiu rdzeni, nie uzyskujemy przyspieszenia 8×, ponieważ
początkowych 20 s nie znika. Nawet przy dowolnie wielu rdzeniach granicą
byłoby `1 / 0,2 = 5×`. Jest to idealny model: pomija m.in. czas tworzenia
zadań, synchronizację, nierówny podział pracy i ograniczenia pamięci.
Rzeczywisty wynik należy zmierzyć; może być również wolniejszy od
sekwencyjnego.

---

## 8. Kod demonstracyjny

📄 [`code/ThreadingIntroDemo.java`](code/ThreadingIntroDemo.java)

Kluczowe sekcje:
- `part1_SequentialVsParallel()` — porównanie czasu sekwencyjnie vs równolegle
- `part2_SimpleThread()` — minimalny wątek na bazie lambdy (`Runnable`)
- `part3_Alternatives()` — `ExecutorService`, `Callable/Future`, `newVirtualThreadPerTaskExecutor()`

### Uruchomienie

```powershell
cd C:\home\gitHub\oop-concepts-java\02_OOP\src
javac -d _07_watki/out _07_watki/_01_wprowadzenie/code/ThreadingIntroDemo.java
java  -cp _07_watki/out _07_watki._01_wprowadzenie.code.ThreadingIntroDemo
```

---

## 9. Pytania kontrolne

1. Jakie są dwa główne powody używania wielowątkowości (CPU-bound vs I/O-bound)?
2. Dlaczego przyspieszenie przy 8 rdzeniach nie wynosi 8×? (prawo Amdahla)
3. Jaka jest różnica między `Runnable` a `Callable`?
4. Co to jest wątek wirtualny (Java 21) i jaką przewagę ma nad zwykłym wątkiem?

---

## 📚 Literatura i źródła

- Brian Goetz et al., *Java Concurrency in Practice*, Addison-Wesley, 2006 — rozdział 1
- [Oracle Tutorial — Concurrency](https://docs.oracle.com/javase/tutorial/essential/concurrency/)
- [JEP 444 — Virtual Threads (Java 21)](https://openjdk.org/jeps/444)
- Gene Amdahl, *Validity of the Single Processor Approach to Achieving Large-Scale Computing Capabilities*, 1967

