package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.config.ConfigSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GroundTruth;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.Scenario;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.IndicatorParameter;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.evaluation.Detection.Method;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.scoring.LogisticRegression;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelMetrics;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelSettings;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelTrainer;
import at.technikum.wi23b097.fruehwarnsystem.scoring.Observation;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;
import at.technikum.wi23b097.fruehwarnsystem.scoring.Standardizer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Zusätzliche Auswertung „Lernkurve“ (TA-11, FA-20 teilw.): Wie gut wird das Modell mit weniger Trainingsprojekten?
 * <p>
 * Je Evaluations-Seed (42–51) wird wie in {@link SeedContext} erzeugt, eingelesen und aufgeteilt. Trainiert wird
 * genauso wie in {@link ModelTrainer} (Standardisierung aus den Trainingsdaten, gleiche Lernrate, Iterationen,
 * L2-Stärke, Klassengewichte nach derselben Regel), aber nur auf einer nach Szenario geschichteten Zufallsauswahl von
 * 25, 50, 100, 150 bzw. allen Trainingsprojekten. Getestet wird immer auf denselben Testprojekten wie in der
 * Evaluation, mit der Standardkonfiguration (Gelb ab 40, Rot ab 70).
 * <p>
 * Die Auswertung ändert weder Scoring noch Evaluation und läuft nur auf Wunsch:
 * {@code ./mvnw test -Dtest=LearningCurveTest -Dlernkurve=true}. Ergebnis: {@code target/lernkurve.md}.
 */
@EnabledIfSystemProperty(named = "lernkurve", matches = "true")
class LearningCurveTest {

    private static final int FIRST_SEED = 42;
    private static final int SEEDS = 10;
    private static final int[] SIZES = {25, 50, 100, 150, Integer.MAX_VALUE};
    /** Eigener Zufallsstrom für die Teilmengen, unabhängig von der Aufteilung Training/Test. */
    private static final long SUBSET_STREAM = 0x4C4B;

    private record Run(int size, double auc, double detectionRate, double meanLeadTime, double falseAlarmRate,
                       int criticalProjects, int positiveWeeks, int observations, List<IndicatorCode> negative) {
    }

    @Test
    void learningCurve() throws IOException {
        ModelSettings base = ModelSettings.defaults();
        ConfigSettings defaults = ConfigSettings.defaults();
        ConfigVersion config = new ConfigVersion(Instant.EPOCH, "Lernkurve", defaults.yellowThreshold(),
                defaults.redThreshold(), defaults.trendWeeks(), defaults.trendMinIncrease(), defaults.weightFactors());

        Map<Integer, List<Run>> runs = new LinkedHashMap<>();
        for (int s = 0; s < SEEDS; s++) {
            long seed = FIRST_SEED + s;
            SeedContext context = SeedContext.build(seed, base);
            List<String> order = shuffledByScenario(context, seed);
            for (int size : SIZES) {
                Set<String> subset = stratifiedSubset(context, order, Math.min(size, context.trainingProjects().size()));
                Run run = train(context, subset, config);
                runs.computeIfAbsent(size, key -> new ArrayList<>()).add(run);
                if (size == Integer.MAX_VALUE) {
                    // Kontrolle: mit allen Trainingsprojekten exakt dasselbe Modell wie in der Evaluation
                    assertThat(run.auc()).isEqualTo(context.model().getAuc());
                }
            }
            System.out.printf("Lernkurve Seed %d fertig%n", seed);
        }

        String table = render(runs);
        System.out.println(table);
        Path out = Path.of("target", "lernkurve.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, table);
    }

    /** Trainingsprojekte je Szenario einmal gemischt; kleinere Teilmengen sind in größeren enthalten. */
    private static List<String> shuffledByScenario(SeedContext context, long seed) {
        Random random = new Random(seed ^ SUBSET_STREAM);
        List<String> order = new ArrayList<>();
        for (Scenario scenario : Scenario.values()) {
            List<String> ids = new ArrayList<>(context.trainingProjects().stream()
                    .filter(id -> context.groundTruth().get(id).scenario() == scenario).sorted().toList());
            Collections.shuffle(ids, random);
            order.addAll(ids);
        }
        return order;
    }

    /**
     * Geschichtete Auswahl: je Szenario Anteil × Größe Projekte, abgerundet; die verbleibenden Plätze erhalten die
     * Szenarien mit dem größten Rest (Reihenfolge der Aufzählung bei Gleichstand).
     */
    private static Set<String> stratifiedSubset(SeedContext context, List<String> order, int size) {
        Map<Scenario, List<String>> byScenario = new EnumMap<>(Scenario.class);
        for (String id : order) {
            byScenario.computeIfAbsent(context.groundTruth().get(id).scenario(), key -> new ArrayList<>()).add(id);
        }
        int total = order.size();
        Map<Scenario, Integer> counts = new EnumMap<>(Scenario.class);
        Map<Scenario, Double> remainders = new EnumMap<>(Scenario.class);
        int assigned = 0;
        for (Map.Entry<Scenario, List<String>> entry : byScenario.entrySet()) {
            double exact = (double) size * entry.getValue().size() / total;
            counts.put(entry.getKey(), (int) Math.floor(exact));
            remainders.put(entry.getKey(), exact - Math.floor(exact));
            assigned += (int) Math.floor(exact);
        }
        List<Scenario> byRemainder = new ArrayList<>(remainders.keySet());
        byRemainder.sort((a, b) -> Double.compare(remainders.get(b), remainders.get(a)));
        for (int i = 0; assigned < size; i++, assigned++) {
            counts.merge(byRemainder.get(i), 1, Integer::sum);
        }
        Set<String> subset = new HashSet<>();
        counts.forEach((scenario, count) -> subset.addAll(byScenario.get(scenario).subList(0, count)));
        return subset;
    }

    /** Training wie {@link ModelTrainer#train}, nur auf den Beobachtungen der ausgewählten Projekte. */
    private static Run train(SeedContext context, Set<String> subset, ConfigVersion config) {
        ModelSettings settings = context.modelSettings();
        List<Observation> training = context.training().stream()
                .filter(observation -> subset.contains(observation.projectId())).toList();
        Standardizer standardizer = Standardizer.fit(training);
        double[][] x = new double[training.size()][];
        int[] labels = new int[training.size()];
        for (int i = 0; i < training.size(); i++) {
            x[i] = standardizer.z(training.get(i));
            labels[i] = training.get(i).label();
        }
        LogisticRegression.Result regression = LogisticRegression.train(x, labels, settings.learningRate(),
                settings.iterations(), settings.l2Strength());
        List<IndicatorParameter> parameters = new ArrayList<>();
        for (IndicatorCode code : IndicatorCode.values()) {
            int j = code.ordinal();
            parameters.add(new IndicatorParameter(code, regression.weights()[j], standardizer.means()[j],
                    standardizer.standardDeviations()[j], standardizer.imputedCounts()[j]));
        }
        ModelVersion model = new ModelVersion(Instant.EPOCH, "Lernkurve", settings.seed(), settings.learningRate(),
                settings.iterations(), settings.l2Strength(), settings.horizonWeeks(), settings.testShare());
        model.setModel(regression.intercept(), parameters, regression.positiveClassWeight(),
                regression.negativeClassWeight());

        List<Observation> test = context.test();
        double[] scores = new double[test.size()];
        int[] testLabels = new int[test.size()];
        for (int i = 0; i < test.size(); i++) {
            scores[i] = RiskScorer.assess(model, test.get(i).indicators()).score();
            testLabels[i] = test.get(i).label();
        }
        Detection.Result detection = Detection.evaluate(Detection.timelines(
                context.histories(context.testProjects()), Method.SYSTEM_RED, model, config));

        int critical = (int) subset.stream().map(id -> context.groundTruth().get(id))
                .filter(truth -> truth.criticalWeek() != null).count();
        int positives = 0;
        for (int label : labels) {
            positives += label;
        }
        return new Run(subset.size(), ModelMetrics.auc(scores, testLabels), detection.detectionRate(),
                detection.meanLeadTime(), detection.falseAlarmRate(), critical, positives, training.size(),
                ModelTrainer.negativeWeights(model));
    }

    private static String render(Map<Integer, List<Run>> runs) {
        StringBuilder text = new StringBuilder();
        text.append("# Lernkurve (Seeds ").append(FIRST_SEED).append("–").append(FIRST_SEED + SEEDS - 1)
                .append(", Mittelwert ± Standardabweichung)\n\n");
        text.append("| Trainingsprojekte | AUC | Erkennungsrate (Rot ab 70) | Vorlaufzeit (Wochen) | Falschalarmrate "
                + "| kritische Projekte im Training | positive Wochen im Training | Trainingswochen "
                + "| Seeds mit negativem Gewicht |\n");
        text.append("|---|---|---|---|---|---|---|---|---|\n");
        runs.forEach((size, list) -> {
            long withNegative = list.stream().filter(run -> !run.negative().isEmpty()).count();
            Map<IndicatorCode, Integer> negativeCodes = new EnumMap<>(IndicatorCode.class);
            list.forEach(run -> run.negative().forEach(code -> negativeCodes.merge(code, 1, Integer::sum)));
            text.append("| ").append(size == Integer.MAX_VALUE ? "alle (" + format(list, Run::size, 0) + ")"
                            : size)
                    .append(" | ").append(format(list, Run::auc, 3))
                    .append(" | ").append(format(list, Run::detectionRate, 3))
                    .append(" | ").append(format(list, Run::meanLeadTime, 2))
                    .append(" | ").append(format(list, Run::falseAlarmRate, 3))
                    .append(" | ").append(format(list, Run::criticalProjects, 1))
                    .append(" | ").append(format(list, Run::positiveWeeks, 1))
                    .append(" | ").append(format(list, Run::observations, 0))
                    .append(" | ").append(withNegative).append(" von ").append(list.size())
                    .append(negativeCodes.isEmpty() ? "" : " " + negativeCodes)
                    .append(" |\n");
        });
        return text.toString();
    }

    private static String format(List<Run> runs, java.util.function.ToDoubleFunction<Run> value, int digits) {
        List<Double> values = runs.stream().map(value::applyAsDouble).toList();
        Stats.Summary summary = Stats.summarize(values);
        String pattern = "%." + digits + "f ± %." + digits + "f";
        return String.format(Locale.GERMANY, pattern, summary.mean(), summary.standardDeviation());
    }
}
