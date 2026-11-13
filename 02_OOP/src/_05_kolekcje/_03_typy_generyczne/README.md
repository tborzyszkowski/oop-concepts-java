# Moduł 5.3: Typy generyczne — historia i zastosowanie

## Wprowadzenie

### 🎯 Czego nauczysz się w tym module?

- Zrozumiesz, **dlaczego typy generyczne** zostały wprowadzone do Javy (Java 5, 2004).
- Nauczysz się **pisać klasy i metody generyczne**.
- Poznasz **wildcard** (`?`) i regułę **PECS** (*Producer Extends, Consumer Super*).
- Zrozumiesz **type erasure** — jak JVM obsługuje generyki w runtime.
- Zobaczysz praktyczne zastosowanie generyków do kolekcji.

---

## Kontekst historyczny

Przed generykami kolekcje przechowywały elementy jako `Object`. Błąd typu
często ujawniał się dopiero podczas rzutowania w czasie działania. Generyki
pozwalają kompilatorowi sprawdzić zgodność typów wcześniej, zachowując przy
tym zgodność binarną starszych bibliotek dzięki type erasure.

W nowym kodzie unikaj **raw types** (`List list`), deklaruj zmienne przez
interfejs (`List<String>`) i używaj ograniczeń typu tylko wtedy, gdy są częścią
rzeczywistego kontraktu metody.

| Wersja | Rok | Zmiana |
|--------|-----|--------|
| Java 1.0 | 1996 | Brak generyków; kolekcje operują na `Object` |
| Java 1.2 | 1998 | JCF (bez generyków) — wymaga rzutów przy każdym pobraniu |
| Java 5 | 2004 | **Typy generyczne** — bezpieczeństwo typów w compile time |
| Java 7 | 2011 | Operator diamond `<>` — `new ArrayList<>()` |

```java
// Java 1.4 — stary styl (raw types)
List list = new ArrayList();
list.add("tekst");
String s = (String) list.get(0);   // wymaga rzutu, ryzyko ClassCastException

// Java 5+ — z generykami
List<String> list = new ArrayList<>();
list.add("tekst");
String s = list.get(0);            // bez rzutu, bezpiecznie
```

Pełny przykład: [`code/GenericsDemo.java`](code/GenericsDemo.java)

---

## Diagram — klasy generyczne i reguła PECS

![Typy generyczne — koncepcje](diagrams/generics.png)

*Źródło: `diagrams/generics.puml`*

---

## Klasa generyczna

```java
class Pair<A, B> {
    private final A first;
    private final B second;

    Pair(A first, B second) { this.first = first; this.second = second; }

    A getFirst()  { return first; }
    B getSecond() { return second; }

    // Metoda generyczna wewnątrz klasy generycznej
    <C> Pair<A, C> withSecond(C newSecond) {
        return new Pair<>(this.first, newSecond);
    }
}

// Użycie:
Pair<String, Integer> p1 = new Pair<>("klucz", 42);
Pair<String, Double>  p2 = p1.withSecond(3.14);
```

Parametry typów mogą mieć dowolne nazwy, ale konwencja:
- `T` — Type (ogólny)
- `E` — Element (kolekcje)
- `K`, `V` — Key, Value (mapy)
- `N` — Number

---

## Metoda generyczna

```java
static <T extends Comparable<T>> T max(T a, T b) {
    return a.compareTo(b) >= 0 ? a : b;
}

max(3, 7)               // → 7 (Integer)
max("jabłko", "gruszka")// → "jabłko" (String, alfabetycznie)
```

Parametr `<T extends Comparable<T>>` to **ograniczenie górne** — `T` musi implementować `Comparable<T>`.

Generyki działają głównie na etapie kompilacji. Dzięki nim kompilator wie,
że `List<String>` może przyjmować tylko `String`, a kod odczytujący element
nie musi wykonywać jawnego rzutowania. Nie oznacza to jednak, że
`List<String>` i `List<Integer>` są różnymi klasami w JVM - po kompilacji
parametry typów są usuwane przez type erasure.

---

## Wildcard i reguła PECS

### `? extends T` — *Producer Extends*

Odczytujemy elementy z kolekcji (kolekcja **produkuje** elementy):

```java
static double sumNumbers(List<? extends Number> numbers) {
    double sum = 0;
    for (Number n : numbers) sum += n.doubleValue();  // OK
    return sum;
}

sumNumbers(new ArrayList<Integer>());   // ✅
sumNumbers(new ArrayList<Double>());    // ✅
sumNumbers(new ArrayList<Number>());    // ✅
// numbers.add(1.0);  // ← błąd kompilacji — nie wiadomo jaki konkretny typ
```

### `? super T` — *Consumer Super*

Zapisujemy elementy do kolekcji (kolekcja **konsumuje** elementy):

```java
static void addNumbers(List<? super Integer> target, int count) {
    for (int i = 1; i <= count; i++) target.add(i);  // OK
}

addNumbers(new ArrayList<Integer>(), 5);  // ✅
addNumbers(new ArrayList<Number>(), 5);   // ✅
addNumbers(new ArrayList<Object>(), 5);   // ✅
```

### Reguła PECS w skrócie

```
Używasz kolekcji jako źródła danych (czytasz)?  → ? extends T
Używasz kolekcji jako celu danych (piszesz)?    → ? super T
Robisz i jedno, i drugie?                       → użyj T
```

PECS dotyczy punktu widzenia metody, nie nazwy zmiennej. Ta sama lista może
być producentem dla jednej metody i konsumentem dla innej. Jeśli operacja
ma zarówno dodawać, jak i odczytywać konkretny typ, jawny parametr `T` często
lepiej opisuje kontrakt niż wildcard.

Przykładowa metoda kopiuje liczby z listy źródłowej do listy docelowej:

```java
static <T> void copyNumbers(
        List<? extends T> source,
        List<? super T> destination) {
    for (T value : source) {
        destination.add(value);
    }
}

List<Integer> integers = List.of(1, 2, 3);
List<Number> numbers = new ArrayList<>();
copyNumbers(integers, numbers);  // Integer jest Number
```

Źródło jest producentem `T`, więc używa `extends`; cel jest konsumentem `T`,
więc używa `super`. Dzięki temu metoda działa także dla list o różnych,
zgodnych typach, bez rzutowań.

---

## Type Erasure — jak JVM obsługuje generyki

Java sprawdza generyki przede wszystkim **podczas kompilacji**. Kompilator `javac`
wykorzystuje informację o typach, aby odrzucić niepoprawne operacje, a następnie
przekształca typy generyczne zgodnie z regułami *type erasure*. JVM wykonuje już
zwykły bytecode — nie tworzy osobnych klas dla różnych argumentów typu.

```java
List<String> names = new ArrayList<>();
names.add("Ala");
String name = names.get(0);
```

W uproszczeniu skompilowany kod odpowiada użyciu surowego `List`, a przy pobraniu
elementu zawiera rzutowanie:

```java
List names = new ArrayList();
names.add("Ala");                    // metoda przyjmuje Object
String name = (String) names.get(0); // get zwraca Object; javac dodaje checkcast
```

To uproszczony obraz działania kompilatora, nie zalecany kod źródłowy. W praktyce
pisz `List<String>`: wtedy kompilator sprawdzi typ przy `add`, a rzutowanie
potrzebne po `get` wygeneruje sam.

### Co dokładnie jest wymazywane?

- `List<String>` i `List<Integer>` mają w runtime tę samą klasę `List`;
  dla utworzonych list `getClass()` zwróci `ArrayList.class`.
- Zmienna typu bez ograniczenia, np. `T`, jest zastępowana przez `Object`.
- Zmienna z ograniczeniem jest zastępowana przez jej pierwsze ograniczenie:
  `T extends Number` przez `Number`, a `T extends Number & Comparable<T>`
  również przez `Number`. Kolejność ograniczeń ma więc znaczenie.
- Przy odczycie `T` kompilator wstawia odpowiednie rzutowanie w miejscu użycia.
  Dlatego typowy bytecode pobierania `String` z listy zawiera `checkcast String`.

Przykład z ograniczeniem:

```java
static <T extends Number> double asDouble(T value) {
    return value.doubleValue();
}
```

Po wymazaniu typ parametru `T` jest `Number`, więc bytecode może wywołać
`Number.doubleValue()`. Dla nieograniczonego `<T>` odpowiednim typem byłby
`Object`.

### Ten sam typ obiektu w runtime

```java
List<String> strings = new ArrayList<>();
List<Integer> ints   = new ArrayList<>();

strings.getClass() == ints.getClass(); // true
strings.getClass().getName();          // "java.util.ArrayList"
```

`strings` nie przechowuje przy sobie informacji „zostałem utworzony jako
`ArrayList<String>`”. Przypisanie tej samej listy do referencji `List<Integer>`
nie jest legalne w typowanym kodzie, ale można ominąć sprawdzenie przez raw type:

```java
List<String> strings = new ArrayList<>();
List raw = strings;        // ostrzeżenie kompilatora
raw.add(42);               // możliwe, bo raw List przyjmuje Object
String text = strings.get(0); // ClassCastException przy wygenerowanym rzutowaniu
```

Błąd ujawnia się dopiero podczas odczytu. To przykład *heap pollution* — obiekt
generycznej kolekcji zawiera wartość niezgodną z typem, który sugeruje typowana
referencja.

### Metody mostkujące (*bridge methods*)

Wymazywanie może zmienić sygnaturę metody. Kompilator generuje wtedy syntetyczną
metodę mostkującą, aby nadpisywanie i polimorfizm nadal działały. Przykładowo
`Box<T>.set(T)` po wymazaniu staje się `set(Object)`, podczas gdy
`StringBox extends Box<String>` deklaruje `set(String)`. Mostek o sygnaturze
`set(Object)` przekazuje wywołanie dalej do `set(String)` (z kontrolnym
rzutowaniem). Demo w `GenericsDemo` sprawdza takie metody przez refleksję.

### Co z tego wynika?

- Nie można utworzyć tablicy parametru typu: `new T[]`. Tablice znają typ
  komponentu w runtime, a `T` po wymazaniu nie identyfikuje konkretnego typu.
- Nie można sprawdzić `obj instanceof List<String>` — taki argument typu nie
  jest dostępny dla sprawdzenia w runtime. Można sprawdzić `obj instanceof List<?>`,
  bo test dotyczy samego `List`, bez założenia o typie elementów.
- Nie można przeciążyć metod wyłącznie parametrem generycznym:
  `process(List<String>)` i `process(List<Integer>)` po wymazaniu mają tę samą
  sygnaturę `process(List)`.

### Wymazywanie nie usuwa całej informacji z pliku `.class`

Pliki `.class` mogą zachować atrybut `Signature` z opisem deklaracji generycznej.
Refleksja potrafi więc odczytać np. że klasa została **zadeklarowana** jako
`Box<T>`. Nie oznacza to, że konkretny obiekt pamięta użyty argument `String`:
`getClass()` nadal zwraca wspólną klasę `Box`, a `List<String>.class` nie istnieje.
Metadane deklaracji i typ konkretnego obiektu to dwie różne rzeczy.

Jeśli metoda musi utworzyć obiekt określonej klasy w czasie działania,
przekaż token klasy:

```java
static <T> T create(Class<T> type) throws ReflectiveOperationException {
    return type.getDeclaredConstructor().newInstance();
}

String value = create(String.class);
```

Token `Class<T>` przekazuje informację o klasie `T`, ale nie przywraca w runtime
argumentu generycznego kolekcji — `List<String>.class` nadal nie istnieje.
`List.class` może być tokenem klasy listy, lecz nie informuje, jaki typ elementów
powinna ona zawierać.

### Podejrzyj wygenerowany bytecode

Po uruchomieniu `run-examples.ps1` można obejrzeć bytecode metod generycznych
i mostków. `javap` jest narzędziem JDK, więc musi być zainstalowany pełny JDK
(nie samo JRE). Skrypt wymaga JDK 21 lub nowszego, ponieważ kompiluje kod z
opcją `--release 21`.

W PowerShell przejdź do katalogu modułu i skompiluj przykłady:

```powershell
Set-Location "C:\home\gitHub\oop-concepts-java\02_OOP\src\_05_kolekcje\_03_typy_generyczne"
.\run-examples.ps1
```

W `cmd.exe` użyj `cd /d`, a skrypt PowerShell uruchom przez
`powershell.exe`:

```cmd
cd /d "C:\home\gitHub\oop-concepts-java\02_OOP\src\_05_kolekcje\_03_typy_generyczne"
set "JAVA_HOME=C:\Program Files\Java\jdk-23"
set "PATH=%JAVA_HOME%\bin;%PATH%"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File ".\run-examples.ps1"
javap -version
javap -c -p -s -classpath out "_05_kolekcje._03_typy_generyczne.code.GenericsDemo$StringBox"
```

Wartość `JAVA_HOME` dostosuj do katalogu zainstalowanego JDK. Polecenia
`set` zmieniają zmienne tylko w bieżącym oknie `cmd.exe`; jeśli `JAVA_HOME`
jest już poprawnie ustawione, można pominąć jego pierwszą linię.

Jeśli komunikat mówi, że `javap` nie jest rozpoznawany, sprawdź, czy
`JAVA_HOME` wskazuje katalog JDK, a następnie dodaj jego katalog `bin` do
`PATH` w bieżącej sesji PowerShell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-23"  # dostosuj do swojej instalacji
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
javap -version
```

Gdy `javap -version` wyświetli wersję, uruchom:

```powershell
javap -c -p -s -classpath out '_05_kolekcje._03_typy_generyczne.code.GenericsDemo$StringBox'
```

Jeśli nie chcesz zmieniać `PATH`, możesz wywołać narzędzie bezpośrednio
z katalogu JDK:

```powershell
& "$env:JAVA_HOME\bin\javap.exe" -c -p -s -classpath .\out '_05_kolekcje._03_typy_generyczne.code.GenericsDemo$StringBox'
```

Jeżeli ścieżka `"$env:JAVA_HOME\bin\javap.exe"` nie istnieje, zainstaluj JDK
21+ i ustaw `JAVA_HOME` na jego katalog główny. Polecenie `javap` uruchamiaj
z katalogu modułu, ponieważ `out` jest ścieżką względną do tego katalogu.

Szukaj metod oznaczonych deskryptorami z `Object` oraz instrukcji `checkcast`.
Opcja `-c` pokazuje instrukcje bytecode, `-s` deskryptory wymazanych sygnatur,
a `-p` uwzględnia także metody niepubliczne.

---

## Generyczny Stack — praktyczny przykład

```java
class Stack<T> {
    private final Deque<T> storage = new ArrayDeque<>();

    void push(T item) { storage.push(item); }
    T pop()          { return storage.pop(); }
    T peek()         { return storage.peek(); }
    boolean isEmpty() { return storage.isEmpty(); }
}

Stack<String> stack = new Stack<>();
stack.push("Java"); stack.push("Generics");
System.out.println(stack.pop());   // "Generics"
```

---

## ⚠️ Najczęstsze błędy

1. **Raw types** — `List list = new ArrayList()` zamiast `List<String>`. Wyłącza sprawdzanie typów i generuje ostrzeżenia.
2. **Heap pollution** — mieszanie raw types i generyków może spowodować `ClassCastException` w nieoczekiwanym miejscu.
3. **Brak operatora diamond** — `new ArrayList<String>()` zamiast `new ArrayList<>()` (Java 7+) — zbędna redundancja.

---

## Uruchomienie przykładów

```powershell
Set-Location "C:\home\gitHub\oop-concepts-java\02_OOP\src\_05_kolekcje\_03_typy_generyczne"
.\run-examples.ps1
```

## Pytania kontrolne

1. Dlaczego `List<Object>` nie jest nadtypem `List<String>`?
2. Kiedy stosujemy `? super T`, a kiedy `? extends T`?
3. Jaki problem rozwiazuje type erasure, a jaki tworzy?


---

## 📚 Literatura i materiały dodatkowe

- **Oracle Tutorial — Generics:** <https://docs.oracle.com/javase/tutorial/java/generics/index.html>
- **Effective Java (3rd ed.)**, Joshua Bloch — Items 26–33 (Generics)
- **JEP 218 — Generics over primitive types (Project Valhalla):** <https://openjdk.org/jeps/218>
- **Baeldung — Java Generics:** <https://www.baeldung.com/java-generics>
- **Angelika Langer — Java Generics FAQ:** <http://www.angelikalanger.com/GenericsFAQ/JavaGenericsFAQ.html>
