# Moduł 5.9: Projekt — Solver Anagramów

## Wprowadzenie

Ten moduł integruje wszystkie wcześniej poznane koncepcje (kolekcje, mapy, iteratory, komparatory, strumienie) w jednym, praktycznym programie.

### 🎯 Czego nauczysz się w tym projekcie?

- Jak stosować **kolekcje i mapy** do rozwiązania realnego problemu.
- Jak **porównać podejście imperatywne** (pętle, computeIfAbsent) z **funkcyjnym** (Stream API).
- Jak budować **algorytm grupowania** oparty na kluczach kanonikach.
- Jak używać **wielu kolekcji razem** (HashMap, List, TreeMap, PriorityQueue).
- Jak wczytać około 100 000 słów z pliku za pomocą obiektu `Scanner`.
- Jak mierzyć osobno czas, liczbę operacji i użycie pamięci dla kolejnych etapów.

---

## Opis problemu

**Anagramy** to słowa zbudowane z tych samych liter w różnej kolejności.
Przykłady: `rak`, `kar`, `ark` — wszystkie zawierają litery {a, k, r}.

**Zadanie:** dla podanej listy słów, znajdź wszystkie grupy anagramów.

---

## Duży plik wejściowy i `Scanner`

Przykład z `AnagramSolver` używa krótkiej listy zapisanej w kodzie. Do
pomiarów wydajności potrzebujemy danych o stałym rozmiarze i znanym formacie:

```text
caret
carte
cater
crate
...
```

Plik [`data/words-100k.txt`](data/words-100k.txt) zawiera dokładnie 100 000
niepustych wierszy, a każdy wiersz jest jednym słowem. Pierwsze cztery słowa
tworzą znaną grupę dla zapytania `crate`. Wszystkie wpisy są rzeczywistymi,
małymi literami angielskimi słowami z dołączonej listy źródłowej
[`data/english-words-source.txt`](data/english-words-source.txt), a nie
losowymi ciągami znaków. Lista pochodzi z pliku
[`words_alpha.txt`](https://github.com/dwyl/english-words/blob/master/words_alpha.txt)
projektu `dwyl/english-words`, udostępnionego na licencji public domain/Unlicense.
Źródło jest zapisane lokalnie, więc benchmark nie wymaga pobierania danych z
Internetu.

Generator można uruchomić ponownie, jeśli chcemy zmienić rozmiar pliku
(od 4 do 100 000 słów):

```powershell
Set-Location "C:\home\gitHub\oop-concepts-java\02_OOP\src\_05_kolekcje\_09_projekt"
.\generate-word-dataset.ps1 -OutputPath ".\data\words-100k.txt" -Count 100000
```

Wczytywanie odbywa się przez `Scanner` utworzony na bazie buforowanego
`Reader`. `Scanner` czyta całe wiersze, pomija puste linie i zgłasza błąd dla
linii, która zawiera więcej niż jedno słowo:

```java
List<String> words = new ArrayList<>();

try (Scanner scanner = new Scanner(
        Files.newBufferedReader(path, StandardCharsets.UTF_8))) {
    while (scanner.hasNextLine()) {
        String word = scanner.nextLine().trim();
        if (!word.isEmpty()) {
            if (word.chars().anyMatch(Character::isWhitespace)) {
                throw new IllegalArgumentException("Jedno słowo na linię");
            }
            words.add(word);
        }
    }
}
```

`try-with-resources` zamyka `Scanner` oraz bazowy `Reader`, nawet gdy podczas
czytania wystąpi wyjątek. W benchmarku liczba operacji w tym etapie oznacza
liczbę wczytanych, niepustych słów. Lista pozostaje w pamięci, ponieważ oba
warianty muszą przetworzyć dokładnie ten sam zbiór danych.

---

## Diagram — architektura rozwiązania

![Architektura AnagramSolver](diagrams/anagram_design.png)

*Źródło: `diagrams/anagram_design.puml`*

---

## Kluczowa idea: klucz kanoniczny

Każde słowo sprowadzamy do postaci kanonicznej: **posortowane litery**.

```java
static String canonical(String word) {
    char[] chars = word.toLowerCase(Locale.ROOT).toCharArray();
    Arrays.sort(chars);
    return new String(chars);
}

canonical("rak")  // → "akr"
canonical("kar")  // → "akr"
canonical("ark")  // → "akr"
canonical("kat")  // → "akt"
canonical("tak")  // → "akt"
```

Słowa o tym samym kluczu kanonicznym to anagramy. To sprawia, że mogą być
pogrupowane przez `HashMap`. W tym przykładzie wielkość liter jest ignorowana,
ale znaki diakrytyczne pozostają różne (`a` i `ą` to różne litery).
`Locale.ROOT` zapewnia deterministyczną zmianę wielkości liter niezależną od
języka ustawionego w systemie. Implementacja zakłada niepusty, nie-nullowy
argument; pełna aplikacja powinna jawnie określić obsługę `null`, spacji
i normalizacji Unicode (np. złożonego znaku `ą`).

---

## Podejście 1: Imperatywne (pętle + computeIfAbsent)

```java
static Map<String, List<String>> groupAnagramsImperative(List<String> words) {
    Map<String, List<String>> groups = new HashMap<>();

    for (String word : words) {
        String key = canonical(word);
        // computeIfAbsent — jeśli klucza nie ma, utwórz nową listę
        groups.computeIfAbsent(key, k -> new ArrayList<>()).add(word);
    }

    groups.entrySet().removeIf(e -> e.getValue().size() < 2);
    return groups;
}
```

**Złożoność:** koszt to suma `O(kᵢ log kᵢ)` dla długości poszczególnych słów.
Pamięć na klucze i grupy jest proporcjonalna do łącznej liczby
przechowywanych znaków. Gdy alfabet jest mały i ustalony, klucz można
zbudować z histogramu liter zamiast sortowania.

Pełny przykład: [`code/AnagramSolver.java`](code/AnagramSolver.java)

---

## Podejście 2: Stream API (Collectors.groupingBy)

```java
static Map<String, List<String>> groupAnagramsStream(List<String> words) {
    return words.stream()
            .collect(Collectors.groupingBy(AnagramSolver::canonical))  // klucz = canonical
            .entrySet().stream()
            .filter(e -> e.getValue().size() >= 2)   // tylko grupy z co najmniej 2 słowami
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
}
```

**Oba podejścia dają ten sam wynik** — wybór zależy od preferencji i czytelności.

W obu implementacjach warto ustalić kontrakt danych wejściowych: czy `null`,
puste słowa i wielkość liter są dozwolone. Normalizacja powinna zostać
wykonana przed utworzeniem klucza, aby wynik nie zależał przypadkowo od
formatu wejścia.

Pętla dobrze pokazuje moment utworzenia każdej grupy i łatwo ją śledzić
debuggerem. Wariant strumieniowy krótko wyraża grupowanie, ale również tworzy
pośrednią mapę. Przy wyborze kieruj się czytelnością, wymaganiami dotyczącymi
pamięci i pomiarem dla danych docelowych.

---

## Benchmark dla 100 000 słów

Klasa [`code/AnagramBenchmark.java`](code/AnagramBenchmark.java) wykonuje dwa
równoważne scenariusze:

| Etap | Kolekcje bezpośrednio | Stream API | Liczone operacje |
|------|------------------------|------------|------------------|
| 1. Wczytanie | `Scanner` + `ArrayList` | ten sam loader | liczba słów |
| 2. Kanonizacja i grupowanie | `for` + `HashMap` + `computeIfAbsent` | `groupingBy` | liczba słów |
| 3. Filtrowanie | `Iterator.remove()` | `filter` + `toMap` | liczba grup |
| 4. Wyszukanie | `Map.get()` + pętla + sortowanie | `Map.get()` + `stream` + sortowanie | lookup + kandydaci |
| 5. Wypisanie | `System.out` | `System.out` | liczba wypisanych wierszy |

Oba warianty budują indeks kanoniczny przed wyszukaniem zapytania. Dzięki temu
nie skanują ponownie całych 100 000 słów dla każdego zapytania:

```java
String key = canonical("crate");
List<String> candidates = groups.get(key);
```

Budowa indeksu ma koszt zależny od liczby słów i długości słów
(łącznie `O(Σ kᵢ log kᵢ)` przy sortowaniu liter). Samo wyszukanie po
zbudowaniu indeksu ogląda tylko kandydatów z jednej grupy. Dla wielu zapytań
taki indeks jest znacznie lepszy niż każdorazowe wywołanie
`findAnagramsOf`, które sprawdza cały słownik.

### Co dokładnie mierzy program?

Każdy etap ma własny stoper oparty na `System.nanoTime()`. Licznik
**operacji** nie udaje liczby instrukcji procesora — oznacza liczbę
przetworzonych elementów:

- wczytywanie: niepuste wiersze,
- grupowanie: słowa przekazane do kanonizacji,
- filtrowanie: sprawdzone grupy,
- wyszukiwanie: jedno wyszukanie klucza oraz sprawdzenie kandydatów,
- wypisywanie: trzy wiersze wyniku.

Pamięć jest mierzona oddzielnie przez:

```java
Runtime runtime = Runtime.getRuntime();
long usedHeap = runtime.totalMemory() - runtime.freeMemory();
```

Przed każdym scenariuszem program wywołuje `System.gc()`, a następnie zapisuje
użycie sterty przed i po każdym etapie. Raport pokazuje:

- `po etapie` — używaną stertę JVM po zakończeniu etapu,
- `delta` — zmianę względem poprzedniego etapu,
- `od bazowej` — zmianę względem początku scenariusza.

To jest edukacyjny szacunek pamięci zatrzymanej na stercie, a nie dokładny
profiler alokacji. `System.gc()` jest tylko żądaniem dla JVM, odczyt może
zmieniać się między uruchomieniami, a pamięć podręczna systemu plików nie jest
w nim uwzględniona. Dlatego czasy i pamięć należy porównywać medianą kilku
uruchomień, a nie pojedynczą wartością.

### Uruchomienie benchmarku

Skrypt kompiluje oba programy, tworzy plik danych, jeśli go brakuje, i wykonuje
trzy pomiary:

```powershell
Set-Location "C:\home\gitHub\oop-concepts-java\02_OOP\src\_05_kolekcje\_09_projekt"
.\run-examples.ps1
```

Benchmark można uruchomić także bez skryptu. Argumenty oznaczają kolejno:
`ścieżka do pliku`, `słowo szukane`, `liczba pomiarów`:

```powershell
java -cp out _05_kolekcje._09_projekt.code.AnagramBenchmark `
    ".\data\words-100k.txt" crate 5
```

Po każdym pomiarze program wypisuje osobne tabele czasu i pamięci dla obu
podejść. Na końcu pokazuje medianę czasu oraz medianę pamięci zatrzymanej po
każdym etapie. Wyniki powinny być merytorycznie takie same; benchmark kończy
się wyjątkiem, jeśli liczba lub odcisk (hash) grup albo lista znalezionych
anagramów się różnią.

---

## Top N grup i wyszukiwanie anagramów konkretnego słowa

```java
// Top N grup wg rozmiaru
groups.entrySet().stream()
    .sorted(Comparator.comparingInt((Map.Entry<String, List<String>> e) ->
        e.getValue().size()).reversed().thenComparing(Map.Entry::getKey))
    .limit(3)
    .forEach(e -> System.out.println(e.getValue()));

// Anagramy konkretnego słowa
static List<String> findAnagramsOf(String word, List<String> dictionary) {
    String key = canonical(word);
    return dictionary.stream()
            .filter(w -> !w.equalsIgnoreCase(word))
            .filter(w -> canonical(w).equals(key))
            .sorted()
            .collect(Collectors.toList());
}

findAnagramsOf("rak", allWords);  // [ark, kar]
```

---

## Przykładowe wyjście programu

```
=== Demo: grupowanie anagramów ===
Słów wejściowych: 33

--- Podejście imperatywne (pętle + computeIfAbsent) ---
  [akr] → [ark, kar, rak]
  [akt] → [akt, kat, tak]
  [aakrt] → [karta, ratka, tarka]
  ...

=== Top 3 grup (wg rozmiaru) ===
  [karta, ratka, tarka] (klucz: aakrt)
  [ark, kar, rak] (klucz: akr)
  [akt, kat, tak] (klucz: akt)

=== Anagramy słowa 'rak' ===
[ark, kar]
```

---

## Przegląd użytych kolekcji i technik

| Problem | Użyta technika |
|---------|----------------|
| Wczytywanie dużego pliku | `Scanner` + `ArrayList` |
| Grupowanie słów | `HashMap<String, List<String>>` + `computeIfAbsent` |
| Deklaratywne grupowanie | `Collectors.groupingBy` |
| Sortowanie grup | `Comparator.comparingInt().reversed().thenComparing(key)` |
| Top N | `Stream.limit(n)` |
| Usuwanie grup z 1 słowem | `removeIf` |
| Szukanie anagramów | `Stream.filter()` |
| Pomiar czasu | `System.nanoTime()` |
| Szacunek użytej pamięci | `Runtime.totalMemory() - freeMemory()` |

---

## Rozszerzenia dla zaawansowanych

1. **Rozszerz słownik** — dodaj więcej rzeczywistych angielskich słów do listy
   źródłowej, zachowując zasadę jednego słowa w wierszu.
2. **Filtr minimalnej długości** — pokaż tylko anagramy słów o długości ≥ 4.
3. **Wiele zapytań** — zmierz, jak koszt zbudowania indeksu zwraca się przy
   wyszukiwaniu setek słów w tym samym słowniku.
4. **Porównanie loaderów** — porównaj `Scanner` z `BufferedReader` albo
   `Files.lines`, pamiętając o osobnym pomiarze wczytywania.
5. **Palindromy w grupach** — czy w grupie anagramów są palindromy?

---

## Uruchomienie

```powershell
Set-Location "C:\home\gitHub\oop-concepts-java\02_OOP\src\_05_kolekcje\_09_projekt"
.\run-examples.ps1
```

## Pytania kontrolne

1. Co jest kluczem kanonicznym i dlaczego działa?
2. Jak zmienia się złożoność przy bardzo długich słowach?
3. Kiedy wersja imperatywna będzie lepsza od streamowej?
4. Dlaczego pomiar pamięci przez `Runtime` jest tylko przybliżeniem?
5. Który etap dominuje czasowo dla 100 000 słów i dlaczego?
6. Dlaczego indeks `Map<String, List<String>>` jest korzystny przy wielu zapytaniach?

---

## 📚 Literatura i materiały dodatkowe

- **Effective Java (3rd ed.)**, Joshua Bloch — Item 47: Prefer Collection to Stream as a return type
- **Oracle API — Scanner:** <https://docs.oracle.com/en/java/docs/api/java.base/java/util/Scanner.html>
- **Oracle API — Runtime:** <https://docs.oracle.com/en/java/docs/api/java.base/java/lang/Runtime.html>
- **Baeldung — Java groupingBy Collector:** <https://www.baeldung.com/java-groupingby-collector>
- **Algorytm anagramów** opisany w: Sedgewick & Wayne, *Algorithms* (4th ed.), Chapter 5
