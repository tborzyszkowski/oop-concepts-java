package _05_kolekcje._09_projekt.code;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;
import java.util.stream.Collectors;

/**
 * Benchmark wyszukiwania anagramów w dużym słowniku.
 *
 * <p>Każdy scenariusz mierzy cały potok: wczytanie przez Scanner, zbudowanie
 * indeksu anagramów, odfiltrowanie grup jednoelementowych, wyszukanie anagramów
 * słowa oraz wypisanie wyniku. Pomiary pamięci dotyczą użytej sterty JVM i są
 * przybliżeniem, a nie profilem każdej alokacji.
 */
public final class AnagramBenchmark {

    private static final Path DEFAULT_DICTIONARY = Path.of("data", "words-100k.txt");
    private static final String DEFAULT_QUERY = "crate";
    private static final int DEFAULT_RUNS = 3;
    private static final int WARM_UP_ROUNDS = 3;

    private static volatile int warmUpSink;

    private AnagramBenchmark() {
    }

    private record StageValue<T>(T value, long operations) {
    }

    private record StageMetric(
            String name,
            long elapsedNanos,
            long operations,
            long heapBeforeBytes,
            long heapAfterBytes,
            long baselineBytes) {

        private long heapDeltaBytes() {
            return heapAfterBytes - heapBeforeBytes;
        }

        private long retainedFromBaselineBytes() {
            return heapAfterBytes - baselineBytes;
        }
    }

    private record ScenarioResult(
            String approach,
            int inputWords,
            int groupCount,
            int groupsFingerprint,
            List<String> anagrams,
            List<StageMetric> metrics) {
    }

    @FunctionalInterface
    private interface StageAction<T> {
        StageValue<T> run() throws IOException;
    }

    private static final class StageMeter {
        private final long baselineBytes;
        private final List<StageMetric> metrics = new ArrayList<>();

        private StageMeter() {
            baselineBytes = usedHeapBytes();
        }

        private <T> T measure(String name, StageAction<T> action) throws IOException {
            long heapBefore = usedHeapBytes();
            long start = System.nanoTime();
            StageValue<T> measured = action.run();
            long elapsed = System.nanoTime() - start;
            long heapAfter = usedHeapBytes();

            metrics.add(new StageMetric(
                    name,
                    elapsed,
                    measured.operations(),
                    heapBefore,
                    heapAfter,
                    baselineBytes));
            return measured.value();
        }

        private List<StageMetric> metrics() {
            return List.copyOf(metrics);
        }
    }

    public static void main(String[] args) throws IOException {
        Path dictionary = args.length > 0 ? Path.of(args[0]) : DEFAULT_DICTIONARY;
        String query = args.length > 1 ? args[1] : DEFAULT_QUERY;
        int runs = args.length > 2 ? readPositiveInt(args[2], "liczba pomiarów") : DEFAULT_RUNS;

        if (!Files.isRegularFile(dictionary)) {
            throw new IllegalArgumentException(
                    "Nie znaleziono pliku słownika: " + dictionary.toAbsolutePath());
        }

        System.out.printf(
                Locale.ROOT,
                "=== Benchmark anagramów ===%nPlik: %s%nZapytanie: %s%nPomiarów: %d%n",
                dictionary.toAbsolutePath(),
                query,
                runs);

        warmUp();
        System.out.printf(Locale.ROOT, "Rozgrzewka JIT: %,d%n", warmUpSink);

        List<ScenarioResult> collectionRuns = new ArrayList<>();
        List<ScenarioResult> streamRuns = new ArrayList<>();

        for (int run = 1; run <= runs; run++) {
            System.out.printf("%n=== Pomiar %d/%d ===%n", run, runs);

            ScenarioResult collections = runScenario(
                    "Kolekcje bezpośrednio",
                    dictionary,
                    query,
                    false);
            printMetrics(collections);
            collectionRuns.add(collections);

            ScenarioResult streams = runScenario(
                    "Stream API",
                    dictionary,
                    query,
                    true);
            printMetrics(streams);
            streamRuns.add(streams);

            verifySameResult(collections, streams);
        }

        printMedianComparison(collectionRuns, streamRuns);
    }

    private static ScenarioResult runScenario(
            String approach,
            Path dictionary,
            String query,
            boolean streams) throws IOException {
        requestGarbageCollection();
        StageMeter meter = new StageMeter();

        List<String> words = meter.measure(
                "1. Wczytanie danych przez Scanner",
                () -> readWords(dictionary));

        Map<String, List<String>> grouped = meter.measure(
                "2. Kanonizacja i grupowanie",
                () -> streams ? groupWithStreams(words) : groupWithCollections(words));

        Map<String, List<String>> groups = meter.measure(
                "3. Odfiltrowanie grup jednoelementowych",
                () -> streams ? filterWithStreams(grouped) : filterWithCollections(grouped));

        List<String> anagrams = meter.measure(
                "4. Wyszukanie anagramów",
                () -> streams
                        ? findWithStreams(groups, query)
                        : findWithCollections(groups, query));

        meter.measure(
                "5. Wypisanie wyniku",
                () -> {
                    printResult(approach, words.size(), groups.size(), query, anagrams);
                    return new StageValue<>(null, 3);
                });

        return new ScenarioResult(
                approach,
                words.size(),
                groups.size(),
                groups.hashCode(),
                anagrams,
                meter.metrics());
    }

    private static StageValue<List<String>> readWords(Path dictionary) throws IOException {
        List<String> words = new ArrayList<>();
        long operations = 0;

        try (Scanner scanner = new Scanner(
                Files.newBufferedReader(dictionary, StandardCharsets.UTF_8))) {
            while (scanner.hasNextLine()) {
                String word = scanner.nextLine().trim();
                if (word.isEmpty()) {
                    continue;
                }
                if (word.chars().anyMatch(Character::isWhitespace)) {
                    throw new IllegalArgumentException(
                            "Każda niepusta linia musi zawierać jedno słowo: " + word);
                }
                words.add(word);
                operations++;
            }

            IOException scannerException = scanner.ioException();
            if (scannerException != null) {
                throw scannerException;
            }
        }

        return new StageValue<>(words, operations);
    }

    private static StageValue<Map<String, List<String>>> groupWithCollections(
            List<String> words) {
        Map<String, List<String>> groups = new HashMap<>();
        long operations = 0;

        for (String word : words) {
            String key = AnagramSolver.canonical(word);
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(word);
            operations++;
        }

        return new StageValue<>(groups, operations);
    }

    private static StageValue<Map<String, List<String>>> groupWithStreams(
            List<String> words) {
        Map<String, List<String>> groups = words.stream()
                .collect(Collectors.groupingBy(AnagramSolver::canonical));
        return new StageValue<>(groups, words.size());
    }

    private static StageValue<Map<String, List<String>>> filterWithCollections(
            Map<String, List<String>> groups) {
        long operations = 0;
        Iterator<Map.Entry<String, List<String>>> iterator = groups.entrySet().iterator();
        while (iterator.hasNext()) {
            operations++;
            if (iterator.next().getValue().size() < 2) {
                iterator.remove();
            }
        }
        return new StageValue<>(groups, operations);
    }

    private static StageValue<Map<String, List<String>>> filterWithStreams(
            Map<String, List<String>> groups) {
        Map<String, List<String>> filtered = groups.entrySet().stream()
                .filter(entry -> entry.getValue().size() >= 2)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return new StageValue<>(filtered, groups.size());
    }

    private static StageValue<List<String>> findWithCollections(
            Map<String, List<String>> groups,
            String query) {
        String key = AnagramSolver.canonical(query);
        List<String> candidates = groups.get(key);
        if (candidates == null) {
            return new StageValue<>(List.of(), 1);
        }

        List<String> result = new ArrayList<>();
        long operations = 1; // jedno wyszukanie klucza w mapie
        for (String candidate : candidates) {
            operations++;
            if (!candidate.equalsIgnoreCase(query)) {
                result.add(candidate);
            }
        }
        Collections.sort(result);
        return new StageValue<>(List.copyOf(result), operations);
    }

    private static StageValue<List<String>> findWithStreams(
            Map<String, List<String>> groups,
            String query) {
        String key = AnagramSolver.canonical(query);
        List<String> candidates = groups.get(key);
        if (candidates == null) {
            return new StageValue<>(List.of(), 1);
        }

        List<String> result = candidates.stream()
                .filter(candidate -> !candidate.equalsIgnoreCase(query))
                .sorted()
                .toList();
        return new StageValue<>(result, candidates.size() + 1L);
    }

    private static void printResult(
            String approach,
            int inputWords,
            int groupCount,
            String query,
            List<String> anagrams) {
        System.out.printf("%n--- %s ---%n", approach);
        System.out.printf(
                Locale.ROOT,
                "Słów wejściowych: %,d | grup anagramów: %,d%n",
                inputWords,
                groupCount);
        System.out.printf(
                "Anagramy słowa '%s' (%,d): %s%n",
                query,
                anagrams.size(),
                anagrams);
    }

    private static void printMetrics(ScenarioResult result) {
        System.out.printf("%n[%s]%n", result.approach());
        System.out.printf(
                Locale.ROOT,
                "Czas i operacje:%n  %-42s %12s %15s%n",
                "Etap",
                "czas [ms]",
                "operacje");
        for (StageMetric metric : result.metrics()) {
            System.out.printf(
                    Locale.ROOT,
                    "  %-42s %12.3f %,15d%n",
                    metric.name(),
                    metric.elapsedNanos() / 1_000_000.0,
                    metric.operations());
        }

        System.out.printf(
                Locale.ROOT,
                "Pamięć użytej sterty (estymacja):%n  %-42s %15s %15s %15s%n",
                "Etap",
                "po etapie [KiB]",
                "delta [KiB]",
                "od bazowej [KiB]");
        for (StageMetric metric : result.metrics()) {
            System.out.printf(
                    Locale.ROOT,
                    "  %-42s %15s %15s %15s%n",
                    metric.name(),
                    formatKib(metric.heapAfterBytes()),
                    formatSignedKib(metric.heapDeltaBytes()),
                    formatSignedKib(metric.retainedFromBaselineBytes()));
        }
    }

    private static void printMedianComparison(
            List<ScenarioResult> collectionRuns,
            List<ScenarioResult> streamRuns) {
        System.out.println("\n=== Porównanie mediany czasu ===");
        System.out.printf(
                Locale.ROOT,
                "%-42s %15s %15s %15s%n",
                "Etap",
                "kolekcje [ms]",
                "strumienie [ms]",
                "operacje");

        List<StageMetric> firstCollectionRun = collectionRuns.get(0).metrics();
        for (int index = 0; index < firstCollectionRun.size(); index++) {
            StageMetric collectionMetric = firstCollectionRun.get(index);
            StageMetric streamMetric = streamRuns.get(0).metrics().get(index);
            double collectionMillis = medianMillis(collectionRuns, index);
            double streamMillis = medianMillis(streamRuns, index);
            System.out.printf(
                    Locale.ROOT,
                    "%-42s %15.3f %15.3f %d / %d%n",
                    collectionMetric.name(),
                    collectionMillis,
                    streamMillis,
                    collectionMetric.operations(),
                    streamMetric.operations());
        }

        System.out.println("\n=== Porównanie mediany pamięci zatrzymanej po etapie ===");
        System.out.printf(
                Locale.ROOT,
                "%-42s %15s %15s%n",
                "Etap",
                "kolekcje [KiB]",
                "strumienie [KiB]");
        for (int index = 0; index < firstCollectionRun.size(); index++) {
            System.out.printf(
                    Locale.ROOT,
                    "%-42s %15s %15s%n",
                    firstCollectionRun.get(index).name(),
                    formatSignedKib(medianRetainedBytes(collectionRuns, index)),
                    formatSignedKib(medianRetainedBytes(streamRuns, index)));
        }
    }

    private static double medianMillis(List<ScenarioResult> results, int stageIndex) {
        List<Long> elapsedNanos = results.stream()
                .map(result -> result.metrics().get(stageIndex).elapsedNanos())
                .sorted()
                .toList();
        return elapsedNanos.get(elapsedNanos.size() / 2) / 1_000_000.0;
    }

    private static long medianRetainedBytes(List<ScenarioResult> results, int stageIndex) {
        List<Long> retainedBytes = results.stream()
                .map(result -> result.metrics().get(stageIndex).retainedFromBaselineBytes())
                .sorted()
                .toList();
        return retainedBytes.get(retainedBytes.size() / 2);
    }

    private static void verifySameResult(
            ScenarioResult collections,
            ScenarioResult streams) {
        if (collections.inputWords() != streams.inputWords()
                || collections.groupCount() != streams.groupCount()
                || collections.groupsFingerprint() != streams.groupsFingerprint()
                || !collections.anagrams().equals(streams.anagrams())) {
            throw new IllegalStateException(
                    "Podejścia zwróciły różne wyniki — benchmark przerwany.");
        }
    }

    private static void warmUp() {
        List<String> sample = List.of(
                "rak", "kar", "ark", "kat", "tak", "akt", "dom", "mod");

        for (int round = 0; round < WARM_UP_ROUNDS; round++) {
            Map<String, List<String>> collectionGroups =
                    filterWithCollections(groupWithCollections(sample).value()).value();
            Map<String, List<String>> streamGroups =
                    filterWithStreams(groupWithStreams(sample).value()).value();
            warmUpSink += findWithCollections(collectionGroups, "rak").value().size();
            warmUpSink += findWithStreams(streamGroups, "rak").value().size();
        }
    }

    private static int readPositiveInt(String value, String name) {
        int parsed = Integer.parseInt(value);
        if (parsed < 1) {
            throw new IllegalArgumentException(name + " musi być większa od zera.");
        }
        return parsed;
    }

    private static void requestGarbageCollection() {
        System.gc();
    }

    private static long usedHeapBytes() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    private static String formatKib(long bytes) {
        return String.format(Locale.ROOT, "%,.1f", bytes / 1024.0);
    }

    private static String formatSignedKib(long bytes) {
        return String.format(Locale.ROOT, "%+,.1f", bytes / 1024.0);
    }
}
