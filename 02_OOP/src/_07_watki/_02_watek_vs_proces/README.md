# 02 — Wątek a Proces — model wielozadaniowości

## Cel modułu

Zrozumienie różnicy między procesem a wątkiem na poziomie modelu pamięci, kosztu tworzenia i mechanizmu komunikacji. Decyzja kiedy wybrać wieloprocesowość, a kiedy wielowątkowość.

---

## 1. Model pamięci: Proces vs Wątek

![Model pamięci procesu i wątku](diagrams/memory_model.png)

**Diagram może być gęsty na małym ekranie.** Kluczowe obserwacje:
- Każdy proces (A, B) ma niezależną przestrzeń adresową
- W Procesie A wątki 1, 2, 3 dzielą stertę, ale mają osobne stosy
- Proces B ma swoją własną stertę — zasoby są całkowicie oddzielone

**Jeśli diagram jest nieczytelny:** Spróbuj powiększyć widok przeglądarki (Ctrl+) lub przejdź do pliku PNG w folderze `diagrams/`.

**Znaczenie dla programisty:**
- Wątek A1 może modyfikować stertę → wątek A2 to widzi (race condition!)
- Proces B nie widzi ani sterty, ani danych procesie A (bezpieczne, ale wolne)
- Dlatego wielowątkowość wymaga synchronizacji, wieloprocesowość — IPC

---

## 2. Diagram konceptualny

![Wątek vs Proces](diagrams/process_vs_thread.png)

**Uproszczenie dla czytelnośći:**
Wątek to lekka struktura danych (stos + rejestry), wiele może współdzielić Procesem.
Proces to ciężka struktura (pełna przestrzeń adresowa), izolowany od innych.

---

## 3. Czym jest PROCES?

**Proces** to uruchomiona instancja programu z własną, **izolowaną przestrzenią adresową**. 
Każdy proces ma niezależne zasoby:

**Proces** to uruchomiona instancja programu, wyposażona w **izolowaną przestrzeń adresową**:
- własną stertę (heap)
- własny stos
- własne otwarte pliki i gniazda
- oddzielny PID (Process ID)

Procesy komunikują się przez **IPC (Inter-Process Communication)**: pliki, potoki sieciowe,
gniazda, pamięć współdzielona alokowana przez OS. IPC jest powolne, bo wymaga ingerencji
jądra systemu (context switch); zapewnia jednak maksymalną izolację.

W Javie proces to instancja JVM z własnym `java` lub `javaw` procesem OS.

```powershell
# Wypisanie procesów Java
jps                    # Lista PID i nazw głównych klas
jps -l                 # Pełne nazwy klas
Get-Process java       # PowerShell — procesy java.exe
```

Każdy wątek w jednym procesie (JVM) współdzieli jego zasoby (stertę, deskryptory plików).
Błąd w jednym wątku może zepsuć całą JVM dla wszystkich wątków. Dlatego znaczenie ma
solidna synchronizacja i obsługa błędów.

---

## 4. Czym jest WĄTEK?

**Wątek** (ang. thread) to lekka jednostka wykonania **wewnątrz** procesu. Wszyscy wątki
w obrębie jednego procesu:
- dzielą tę samą stertę (heap) — dostęp do tych samych obiektów
- mają własny stos wywołań (stack)
- mają własny licznik programowy (PC — Program Counter)
- mają własne rejestry CPU

Każdy wątek ma **kontekst wykonania** (stack frame, rejestry, licznik instrukcji),
ale współdzielą kod, dane globalne i otwarte zasoby (pliki, gniazda, połączenia DB).
Oznacza to, że wątki mogą się "zepsuć" nawzajem przez zmianę wspólnych zmiennych.

```java
// Wątek jako jednostka pracy
Thread t1 = new Thread(() -> {
    int x = 10;                    // lokalny dla t1 (na stosie t1)
    System.out.println(x);         // każdy wątek pyta swój stos
}, "Worker-1");

Thread t2 = new Thread(() -> {
    int y = 20;                    // lokalny dla t2 (na stosie t2)
    sharedCounter++;               // WSPÓLNY dla obu wątków! (na stercie)
}, "Worker-2");
t1.start();
t2.start();
```

Zmienne lokalne w metodzie (`int x`, `String s`) są tworzone na stosie bieżącego wątku
i są dla niego prywatne. Pola klasy i zmienne statyczne żyją na stercie — są widoczne
dla wszystkich wątków (jeśli będą miały dostęp do referencji).

---

## 5. Tabela porównawcza

| Aspekt | Proces | Wątek |
|--------|--------|-------|
| **Pamięć** | Izolowana przestrzeń adresowa | Wspólna sterta procesu |
| **Koszt tworzenia** | Wysoki (~ms, fork/exec) | Niski (~µs) |
| **Komunikacja** | IPC — wolna, wymaga jądra OS | Bezpośrednia na stercie — szybka |
| **Izolacja awarii** | Silna: błąd w A nie wpływa na B | Słaba: NPE/SIGSEGV zabija cały proces |
| **Przykłady OS** | `fork()` (Unix), `CreateProcess()` (Windows) | `pthread_create()` (C/POSIX), `Thread` (Java) |
| **Java API** | `ProcessBuilder`, `Runtime.exec()` | `new Thread()`, `ExecutorService` |
| **Liczba możliwych instancji** | Dziesiątki (wymaga pamięci jądra) | Tysiące na jednej JVM |

---

## 6. Wielozadaniowość na poziomie procesów

Czasem aplikacja musi uruchomić inny program (np. `python script.py`, `ffmpeg`, `curl`).
W takim wypadku używamy procesów OS:

```java
// Uruchomienie zewnętrznego procesu z Java
// Uwaga: program musi być dostępny w PATH lub ścieżka pełna
ProcessBuilder pb = new ProcessBuilder("java", "-version");

pb.redirectErrorStream(true);    // łączy stderr i stdout w jednym strumieniu
Process p = pb.start();

// Odczyt wyjścia — zwraca się natychmiast, proces działa asynchronicznie
String output = new String(p.getInputStream().readAllBytes());
int exitCode = p.waitFor();      // czeka na zakończenie (odpowiada join() dla wątków)
System.out.println("Output: " + output);
System.out.println("Exit: " + exitCode);
```

`ProcessBuilder` jest wygodny, ale zwróć uwagę: JVM czeka na proces, zamiast
wykonywać jego pracę wewnątrz siebie. Nie mogą dzielić pamięci ani przedmiotów Javy.

---

## 7. Wielozadaniowość na poziomie wątków — race condition

Gdy wątki współdzielą zmienne, mogą się niezamierzone uderzyć. To jest **race condition**:

```java
int[] sharedCounter = {0};             // WSPÓLNY

Thread t1 = new Thread(() -> {
    for (int i = 0; i < 100_000; i++) {
        sharedCounter[0]++;           // ← każdy wątek czyta i pisze — race condition!
    }
});
Thread t2 = new Thread(() -> {
    for (int i = 0; i < 100_000; i++) {
        sharedCounter[0]++;           // ← mogą przeszkadzać sobie w trakcie
    }
});

t1.start(); t2.start();
t1.join();  t2.join();

System.out.println(sharedCounter[0]);
// Możliwy wynik: 137_892 zamiast 200_000!
// Liczba jest niedeterministyczna — każde uruchomienie może dać inny wynik.
```

Gdyby `sharedCounter` była w osobnym procesie, każdy proces miałby SWOJĄ kopię.
Na poziomie wątków musimy ochronić dostęp przez `synchronized` lub użyć `AtomicInteger`.

---

## 8. Wątki demonów JVM

JVM oprócz wątku głównego (`main`) tworzy własne wątki systemowe do wewnętrznych zadań:

```java
Thread gc = new Thread(() -> {
    while (true) collectGarbage();   // JVM garbage collector pracuje w tle
});
gc.setDaemon(true);    // JVM może go zabić przy wyjściu
gc.start();

// Przykłady prawdziwych wątków demonów JVM:
// - GC (Garbage Collector) — czyszczenie pamięci
// - JIT Compiler Thread
// - Finalizer Thread — wywoływanie finalizatorów
// - Signal Dispatcher — obsługa sygnałów OS (SIGTERM, SIGINT)
// - Reference Handler — obsługa referencji słabych i miękkich

// Wątek demoniczny nie blokuje JVM przed zamknięciem
Thread timer = new Thread(() -> System.out.println("Tick..."), "daemon-timer");
timer.setDaemon(true);
timer.start();
System.out.println("Main skończy — demon też się wyłączy");
```

---

## 9. Kod demonstracyjny

📄 [`code/ProcessVsThreadDemo.java`](code/ProcessVsThreadDemo.java)

Sekcje:
- `part1_SharedMemory()` — race condition na `sharedCounter`
- `part2_ProcessMultitasking()` — uruchomienie zewnętrznego procesu (`java -version`)
- `part3_ThreadMultitasking()` — wiele wątków w jednej JVM
- `part4_DaemonVsUser()` — różnica daemon/user thread

### Uruchomienie

```powershell
cd C:\home\gitHub\oop-concepts-java\02_OOP\src
javac -d _07_watki/out _07_watki/_02_watek_vs_proces/code/ProcessVsThreadDemo.java
java  -cp _07_watki/out _07_watki._02_watek_vs_proces.code.ProcessVsThreadDemo
```

---

## 10. Pytania kontrolne

1. Co jest wspólne, a co odrębne dla wątków tego samego procesu?
2. Dlaczego IPC jest wolniejsze niż komunikacja wątkowa? Co jest ceną za tę szybkość?
3. Jaka jest różnica w izolacji awarii między procesem a wątkiem?
4. Kiedy byś wybrał architekturę wieloprocesową zamiast wielowątkowej?

---

## 📚 Literatura i źródła

- [Oracle API — ProcessBuilder](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/ProcessBuilder.html)
- Brian Goetz et al., *Java Concurrency in Practice*, rozdział 1 (Introduction)
- [Oracle Tutorial — Processes and Threads](https://docs.oracle.com/javase/tutorial/essential/concurrency/procthread.html)

