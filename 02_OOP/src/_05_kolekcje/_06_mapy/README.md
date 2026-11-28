# Moduł 5.6: Mapy — interfejs Map i implementacje

## Wprowadzenie

### 🎯 Czego nauczysz się w tym module?

- Zrozumiesz koncepcję **słownika** (mapa klucz→wartość) i kiedy jej używać.
- Poznasz interfejs `Map<K,V>` i jego kluczowe metody.
- Nauczysz się korzystać z `HashMap`, `LinkedHashMap` i `TreeMap`.
- Zobaczysz wzorce: **licznik częstości**, **grupowanie**, **LRU cache**.
- Poznasz nowoczesne metody Java 8+: `merge`, `computeIfAbsent`, `forEach`.

---

## Map a Collection — kluczowa różnica

`Map<K,V>` **nie dziedziczy** po `Collection`. Przechowuje pary (klucz, wartość),
a nie pojedyncze elementy. Przydaje się jako indeks (np. identyfikator → rekord),
słownik tłumaczeń, cache albo licznik częstości:

| Aspekt | Collection | Map |
|--------|-----------|-----|
| Podstawowy element | pojedynczy element | para klucz→wartość |
| Klucze | — | unikalne |
| Wartości | mogą być duplikaty | mogą być duplikaty |
| Dostęp | iteracja lub indeks | przez klucz |

### Jak myśleć o mapie?

Mapa przypomina książkę telefoniczną albo indeks w bazie danych: najpierw
wybieramy **klucz**, a potem odczytujemy przypisaną do niego **wartość**.
Klucz jest identyfikatorem wpisu i w jednej mapie może wystąpić tylko raz.
Wartości nie muszą być unikalne.

```java
Map<String, Integer> stock = new HashMap<>();
stock.put("KAWA-250", 12);
stock.put("HERBATA-100", 12); // ta sama wartość, ale inny klucz
stock.put("KAWA-250", 10);    // aktualizacja istniejącego wpisu

System.out.println(stock.get("KAWA-250")); // 10
```

Ważne jest rozróżnienie między kluczem a wartością. Jeśli jeden klucz ma
łączyć się z wieloma elementami, sama mapa nie wystarczy — wartością może być
kolekcja:

```java
Map<String, List<String>> booksByAuthor = new HashMap<>();
booksByAuthor
    .computeIfAbsent("Olga Tokarczuk", author -> new ArrayList<>())
    .add("Bieguni");
```

Taki układ (`Map<K, List<V>>`) jest często nazywany **multi-mapą**. Mapa
nadal ma jeden wpis dla autora, ale wartość tego wpisu przechowuje wiele
książek.

---

## Diagram — hierarchia Map

![Hierarchia Map](diagrams/map_hierarchy.png)

*Źródło: `diagrams/map_hierarchy.puml`*

---

## Podstawy HashMap

```java
Map<String, Integer> scores = new HashMap<>();
scores.put("Alicja", 95);
scores.put("Bob", 82);
scores.put("Alicja", 99);   // nadpisuje poprzednią wartość!

scores.get("Bob");                      // → 82
scores.get("Diana");                    // → null (brak klucza)
scores.getOrDefault("Diana", 0);        // → 0 (bezpiecznie)
scores.containsKey("Bob");              // → true
scores.containsValue(99);               // → true
scores.remove("Bob");                   // usuwa wpis
```

`put` dodaje wpis albo zastępuje wartość przypisaną do istniejącego klucza.
Zwraca poprzednią wartość, dlatego można sprawdzić, czy operacja była
aktualizacją:

```java
Integer previous = scores.put("Alicja", 100); // previous == 99

scores.putIfAbsent("Bob", 90); // nie zastępuje istniejącej wartości 82
scores.replace("Bob", 85);     // zastępuje tylko istniejący wpis
scores.remove("Bob", 85);      // usuwa tylko, jeśli wartość nadal wynosi 85
```

### Jak `HashMap` znajduje klucz?

W uproszczeniu `HashMap` działa w dwóch krokach:

1. wywołuje `hashCode()` klucza, aby wybrać odpowiedni **bucket** (wiadro),
2. w wybranym bucketcie używa `equals()`, aby znaleźć właściwy klucz
   i rozstrzygnąć ewentualną kolizję hashy.

Dlatego dwa różne klucze mogą mieć ten sam `hashCode()` — kolizja nie jest
błędem. Warunek konieczny jest odwrotny: jeśli dwa klucze są równe według
`equals()`, muszą mieć taki sam `hashCode()`.

```java
record ProductId(String value) {}

Map<ProductId, String> products = new HashMap<>();
products.put(new ProductId("P-100"), "kawa");

// Nowy obiekt działa jako klucz, bo record wygenerował equals/hashCode.
System.out.println(products.get(new ProductId("P-100"))); // kawa
```

Klucz powinien zachować stabilne `equals()` i `hashCode()` (dla `HashMap`)
albo stabilny porządek porównania (dla `TreeMap`) przez cały czas, gdy jest
w mapie. Zmiana pól uczestniczących w tych metodach po `put()` może sprawić,
że wpisu nie da się odnaleźć oczekiwaną metodą. Z tego powodu klucze zwykle
projektuje się jako niemutowalne (`String`, `Integer`, `record` z prostymi
niemutowalnymi polami).

`HashMap` pozwala na jeden klucz `null` i wiele wartości `null`, ale nie jest
bezpieczna dla równoczesnych modyfikacji z wielu wątków. Do zwykłego kodu
jednowątkowego wybieramy ją wtedy, gdy potrzebujemy szybkiego wyszukiwania
po kluczu i nie wymagamy określonej kolejności.

Pełny przykład: [`code/MapDemo.java`](code/MapDemo.java)

### `get`, `null` i brak klucza

`get()` zwraca `null` zarówno wtedy, gdy klucza nie ma, jak i wtedy, gdy mapa
przechowuje dla klucza wartość `null`. Jeśli te przypadki trzeba rozróżnić,
użyj `containsKey()`:

```java
Map<String, String> labels = new HashMap<>();
labels.put("unknown", null);

labels.get("missing") == null;       // brak klucza
labels.get("unknown") == null;       // klucz istnieje, wartość to null
labels.containsKey("missing");       // false
labels.containsKey("unknown");       // true
```

`getOrDefault()` pomaga przy braku klucza, ale nie zastępuje walidacji
wartości, jeśli `null` jest legalnym stanem. Trzeba też uważać na
automatyczne rozpakowanie:

```java
Map<String, Integer> points = new HashMap<>();
int value = points.get("missing"); // NullPointerException przy unboxingu
```

Bezpieczniej użyć `points.getOrDefault("missing", 0)` albo najpierw sprawdzić
obecność klucza.

---

## Iteracja po mapie

```java
Map<String, Integer> ages = Map.of("Jan", 30, "Anna", 25, "Piotr", 35);

// 1. Iteracja po kluczach
for (String key : ages.keySet()) { ... }

// 2. Iteracja po wartościach
for (int age : ages.values()) { ... }

// 3. Iteracja po parach — najpopularniejsze
for (Map.Entry<String, Integer> entry : ages.entrySet()) {
    System.out.println(entry.getKey() + " → " + entry.getValue());
}

// 4. forEach z lambdą (Java 8+)
ages.forEach((name, age) -> System.out.println(name + " lat " + age));
```

`keySet()`, `values()` i `entrySet()` są **widokami** mapy, a nie
niezależnymi kopiami. Zmiana obsługiwanego widoku może zmienić mapę:

```java
Map<String, Integer> counters = new HashMap<>();
counters.put("A", 1);
counters.put("B", 2);

counters.keySet().remove("A");
System.out.println(counters); // {B=2}
```

Jeśli podczas przechodzenia trzeba usuwać wpisy, użyj iteratora i jego
`remove()`, zamiast wywoływać `map.remove()` w zwykłej pętli `for-each`.
Pozwala to uniknąć `ConcurrentModificationException`.

`Map.of(...)` tworzy mapę **niemutowalną** (nie można jej zmieniać i nie
przyjmuje `null`), co jest dobre dla stałych danych:

```java
Map<String, Integer> fixed = Map.of("A", 1, "B", 2);
// fixed.put("C", 3); // UnsupportedOperationException

Map<String, Integer> editable = new HashMap<>(fixed);
editable.put("C", 3);
```

---

## Wzorzec: licznik częstości słów

```java
String text = "kot pies kot ryba pies kot ptak ryba";
Map<String, Integer> freq = new HashMap<>();

for (String word : text.split(" ")) {
    freq.merge(word, 1, Integer::sum);
    // Równoważne: freq.put(word, freq.getOrDefault(word, 0) + 1);
}
// {kot=3, pies=2, ryba=2, ptak=1}
```

`merge(key, value, remappingFunction)` — jeśli klucz nie istnieje, wstawia wartość; jeśli istnieje, łączy przez funkcję.

W liczniku pierwsze wystąpienie słowa zapisuje `1`, a każde kolejne wywołanie
łączy starą wartość z `1` przez `Integer::sum`. Jest to czytelniejsze niż
ręczne sprawdzanie `containsKey()`. Ogólna reguła `merge` jest taka:

```java
Map<String, Integer> counts = new HashMap<>();
counts.merge("kot", 1, Integer::sum); // {kot=1}
counts.merge("kot", 1, Integer::sum); // {kot=2}
counts.merge("kot", 1, Integer::sum); // {kot=3}
```

Jeśli funkcja łączenia zwróci `null`, wpis zostanie usunięty. To bywa
przydatne przy licznikach, które po zmniejszeniu do zera mają znikać.

`HashMap` nie sortuje wpisów. Jeśli wynik ma być uporządkowany według
częstości, sortujemy pary z `entrySet()`:

```java
freq.entrySet().stream()
    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
    .forEach(entry -> System.out.println(entry.getKey() + ": " + entry.getValue()));
```

---

## LinkedHashMap — porządek i LRU cache (Least Recently Used)

`LinkedHashMap` dodaje do `HashMap` połączenia między wpisami, dzięki czemu
może pamiętać kolejność. Domyślnie jest to kolejność **wstawiania**. Gdy
konstruktor otrzyma `accessOrder = true`, kolejność oznacza od najdawniej do
najświeżej używanego wpisu; odczyt przez `get()` przenosi wpis na koniec.

```java
// Zachowuje kolejność wstawiania
Map<String, String> capitals = new LinkedHashMap<>();
capitals.put("Polska", "Warszawa");
capitals.put("Niemcy", "Berlin");
// Klucze zawsze w kolejności: Polska, Niemcy

// LRU Cache (accessOrder=true)
Map<Integer, String> lru = new LinkedHashMap<>(16, 0.75f, true) {
    @Override
    protected boolean removeEldestEntry(Map.Entry<Integer, String> eldest) {
        return size() > 3;   // usuwaj najdawniej używany gdy > 3 elementów
    }
};
```

Prześledźmy kolejność w prostym cache:

```java
lru.put(1, "jeden");
lru.put(2, "dwa");
lru.put(3, "trzy"); // [1, 2, 3]
lru.get(1);         // [2, 3, 1] — 1 stał się najświeższy
lru.put(4, "cztery"); // [3, 1, 4], wpis 2 został usunięty
```

`removeEldestEntry()` jest wywoływane po dodaniu wpisu, więc warunek
`size() > 3` pozwala chwilowo osiągnąć rozmiar 4, a następnie usunąć
najstarszy element. Taki przykład dobrze pokazuje mechanizm LRU, ale
`LinkedHashMap` sam w sobie nie jest cache'em z TTL, limitami pamięci ani
obsługą współbieżności.

---

## TreeMap — posortowane klucze

`TreeMap` przechowuje klucze w porządku naturalnym (`Comparable`) albo według
`Comparator`, przekazanego do konstruktora. Płacimy za to kosztem O(log n),
ale otrzymujemy operacje nawigacyjne, których `HashMap` nie oferuje.

```java
TreeMap<String, Integer> pop = new TreeMap<>();
pop.put("Kraków", 780_000);
pop.put("Warszawa", 1_800_000);
pop.put("Gdańsk", 470_000);

pop.firstKey()           // "Gdańsk"
pop.lastKey()            // "Warszawa"
pop.headMap("Kraków")    // {Gdańsk=470000}   klucze < Kraków
pop.tailMap("Kraków")    // {Kraków=780000, Warszawa=1800000}
```

Operacje zakresowe zwracają widoki mapy. Domyślnie dolna granica jest
włączona, a górna wyłączona:

```java
NavigableMap<String, Integer> central = pop.subMap(
    "Gdańsk", true,
    "Warszawa", false
);
central.put("Poznań", 540_000); // modyfikuje także pop, bo klucz mieści się w zakresie
```

To pozwala przetwarzać tylko fragment danych bez tworzenia kopii. Trzeba
jednak pamiętać, że wpis spoza dozwolonego zakresu nie może zostać dodany
przez taki widok — zgłosi on `IllegalArgumentException`.

Przykład wyszukania najbliższego terminu pokazuje, po co potrzebny jest
porządek kluczy:

```java
import java.time.LocalDate;

NavigableMap<LocalDate, String> appointments = new TreeMap<>();
appointments.put(LocalDate.of(2026, 12, 1), "dentysta");
appointments.put(LocalDate.of(2026, 12, 5), "przegląd");

Map.Entry<LocalDate, String> next =
    appointments.ceilingEntry(LocalDate.of(2026, 12, 3));
// 2026-12-05=przegląd
```

Przy porządku naturalnym `TreeMap` nie przyjmuje klucza `null`. Własny
komparator może jawnie zdefiniować obsługę `null`, ale zwykle lepiej
zwalidować brakujący klucz wcześniej.

---

## computeIfAbsent — grupowanie

`computeIfAbsent` tworzy wartość dopiero wtedy, gdy klucz nie ma jeszcze
przypisanej wartości. Zwraca znalezioną albo nowo utworzoną wartość, dzięki
czemu można od razu wywołać na niej `add()`:

```java
Map<Character, List<String>> byInitial = new TreeMap<>();
for (String name : names) {
    char initial = name.charAt(0);
    byInitial.computeIfAbsent(initial, k -> new ArrayList<>()).add(name);
}
// A: [Anna, Adam]
// B: [Bartek, Beata]
```

Bez `computeIfAbsent` ten sam kod wymagałby jawnego warunku:

```java
List<String> group = byInitial.get(initial);
if (group == null) {
    group = new ArrayList<>();
    byInitial.put(initial, group);
}
group.add(name);
```

Wartość nie musi być listą. W zależności od reguły biznesowej można
grupować do `Set` (bez duplikatów), `Queue` albo innej własnej kolekcji.

---

## Tabela porównawcza implementacji Map

| | HashMap | LinkedHashMap | TreeMap | EnumMap |
|--|---------|--------------|---------|---------|
| `put`/`get` | O(1) średnio | O(1) średnio | O(log n) | O(1) |
| Porządek kluczy | brak | wstawiania lub dostępu* | posortowany | kolejność enum |
| Klucze `null` | jeden | jeden | zależy od komparatora** | niedozwolone |
| Wartości `null` | dozwolone | dozwolone | dozwolone | dozwolone |
| Zastosowanie | szybki indeks | LRU, kolejność | zakresy i sortowanie | enum→wartość |

`LinkedHashMap` domyślnie zachowuje kolejność wstawiania; kolejność dostępu
trzeba włączyć parametrem konstruktora `accessOrder`. `TreeMap` z porządkiem
naturalnym nie przyjmuje klucza `null`, ale własny komparator może go obsłużyć.
`getOrDefault(k, d)` zwraca `d` tylko wtedy, gdy klucz `k` nie istnieje;
jeśli klucz istnieje i jest skojarzony z `null`, wynikiem pozostaje `null`.

### `EnumMap` — specjalny przypadek klucza typu `enum`

Jeśli klucz ma skończony zbiór wartości opisany przez `enum`, `EnumMap` jest
czytelniejszy i zwykle oszczędniejszy niż `HashMap`:

```java
enum Status { NOWE, W_REALIZACJI, ZAKONCZONE }

EnumMap<Status, Integer> counters = new EnumMap<>(Status.class);
counters.put(Status.NOWE, 12);
counters.put(Status.ZAKONCZONE, 8);

// Iteracja odbywa się w kolejności deklaracji wartości enum.
counters.forEach((status, count) ->
    System.out.println(status + ": " + count));
```

`EnumMap` nie pozwala na `null` jako klucz, ale pozwala przechowywać
`null` jako wartość. Wybieramy go tylko wtedy, gdy typ klucza rzeczywiście
jest `enum`; dla tekstowych lub liczbowych kluczy właściwszy będzie inny
rodzaj mapy.

---

## ⚠️ Najczęstsze błędy

1. **Nieostrożne użycie wyniku `get()`** — sam wynik `null` nie rozróżnia braku klucza od wartości `null`; problem może pojawić się dopiero przy automatycznym rozpakowaniu do typu prymitywnego.
2. **Mutowalny klucz w `HashMap`** — zmiana klucza po wstawieniu „gubi" element (podobny problem jak w `HashSet`).
3. **Założenie, że każda `TreeMap` obsługuje `null`** — przy porządku naturalnym użycie `null` jako klucza zgłosi `NullPointerException`; własny komparator musi jawnie określić jego pozycję.
4. **Założenie, że `HashMap` ma kolejność** — kolejność iteracji nie jest kontraktem i nie powinna sterować logiką programu. Użyj `LinkedHashMap` albo `TreeMap`, jeśli kolejność jest wymaganiem.
5. **Modyfikacja mapy w zwykłym `for-each`** — `map.remove()` podczas iteracji może zakończyć się `ConcurrentModificationException`; do usuwania użyj iteratora.
6. **Próba zmiany mapy utworzonej przez `Map.of()`** — fabryki `Map.of` i `Map.copyOf` zwracają mapy niemutowalne. Utwórz `new HashMap<>(map)`, jeśli potrzebujesz kopii do edycji.

---

## Pytania kontrolne
1. Kiedy `TreeMap` jest uzasadniona mimo wolniejszego `put/get`?
2. Czym różni się brak klucza od klucza z wartością `null`?
3. Jak `computeIfAbsent` upraszcza grupowanie?
4. Dlaczego zmiana pola używanego w `hashCode()` może „zgubić" klucz?
5. Kiedy lepiej użyć `LinkedHashMap`, a kiedy `TreeMap`?

---

## Uruchomienie przykładów

```powershell
Set-Location "C:\home\gitHub\oop-concepts-java\02_OOP\src\_05_kolekcje\_06_mapy"
.\run-examples.ps1
```

---

## 📚 Literatura i materiały dodatkowe

- **Oracle Tutorial — Map Implementations:** <https://docs.oracle.com/javase/tutorial/collections/implementations/map.html>
- **Oracle API — HashMap:** <https://docs.oracle.com/en/java/docs/api/java.base/java/util/HashMap.html>
- **Oracle API — Map:** <https://docs.oracle.com/en/java/docs/api/java.base/java/util/Map.html>
- **Oracle API — LinkedHashMap:** <https://docs.oracle.com/en/java/docs/api/java.base/java/util/LinkedHashMap.html>
- **Oracle API — TreeMap:** <https://docs.oracle.com/en/java/docs/api/java.base/java/util/TreeMap.html>
- **Oracle API — EnumMap:** <https://docs.oracle.com/en/java/docs/api/java.base/java/util/EnumMap.html>
- **Effective Java (3rd ed.)**, Joshua Bloch — Item 57: Minimize the scope of local variables
- **Baeldung — HashMap in Java:** <https://www.baeldung.com/java-hashmap>
- **Baeldung — LinkedHashMap:** <https://www.baeldung.com/java-linked-hashmap>
