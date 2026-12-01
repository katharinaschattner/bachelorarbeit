package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.config.ConfigSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.Scenario;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.evaluation.Detection.Method;
import at.technikum.wi23b097.fruehwarnsystem.evaluation.Detection.Timeline;
import at.technikum.wi23b097.fruehwarnsystem.evaluation.SeedContext.ProjectHistory;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelSettings;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelTrainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * Evaluation der Hypothesen H1–H4 und von TA-08 über mehrere Seeds (Konzept Abschnitt 10).
 * <p>
 * Umsetzung TA-11 (Evaluationsmodus): Je Seed werden historische Daten erzeugt, ein Modell auf 70 % der Projekte
 * trainiert und auf den 30 % Testprojekten ausgewertet. Die Auswertung verwendet weder die Oberfläche noch
 * gespeicherte Bewertungen oder Alerts. Ausgabe: CSV-Dateien mit einer Zeile je Seed (und Variante),
 * {@code zusammenfassung.csv} (Mittelwert, Std, Min, Max über die Seeds) und {@code zusammenfassung.md}.
 * Modell, Schwellen und Generator werden durch die Ergebnisse nicht verändert.
 */
public class EvaluationService {

    private static final Logger LOG = LoggerFactory.getLogger(EvaluationService.class);

    static final String H1A = "H1 (a) Wiederholbarkeit";
    static final String H1B = "H1 (b) Robustheit gegenüber Messrauschen";
    static final String H2_FIDELITY = "H2 Fidelity, Stabilität, Sparsamkeit";
    static final String H2_L2 = "H2 L2-Regularisierung";
    static final String H3 = "H3 Zeit bis zur Risikoerkennung (Testprojekte)";
    static final String H4_THRESHOLDS = "H4 Rot-Schwelle (Testprojekte, Gelb 40)";
    static final String H4_RECOMMENDED = "H4 Empfohlene Rot-Schwelle (gewählt auf Trainingsprojekten)";
    static final String H4_FACTORS = "H4 Gewichtsfaktoren (Testprojekte, Rot ab 70)";
    static final String TA08 = "TA-08 Laufzeit (eine Messreihe mit dem ersten Seed, Median aus den Läufen)";

    // Feste Unterströme je Zweck, damit z. B. eine größere Stichprobe in H1 (a) das Rauschen in H1 (b) nicht ändert
    private static final long STREAM_REPEATABILITY = 0x1A;
    private static final long STREAM_ROBUSTNESS_SAMPLE = 0x1B;
    private static final long STREAM_NOISE = 0x1C;

    private final EvaluationSettings settings;
    private final ModelSettings modelSettings;
    private final ConfigSettings configSettings;
    private final Clock clock;

    public EvaluationService(EvaluationSettings settings, ModelSettings modelSettings, ConfigSettings configSettings,
                             Clock clock) {
        this.settings = settings;
        this.modelSettings = modelSettings;
        this.configSettings = configSettings;
        this.clock = clock;
    }

    /** Führt alle Auswertungen aus und liefert die geschriebenen Dateien. */
    public List<Path> run() {
        ConfigVersion config = new ConfigVersion(Instant.EPOCH, "Evaluation", configSettings.yellowThreshold(),
                configSettings.redThreshold(), configSettings.trendWeeks(), configSettings.trendMinIncrease(),
                configSettings.weightFactors());
        List<String> metadata = metadata(config);
        SeedMetrics metrics = new SeedMetrics();
        Tables tables = new Tables();
        Map<Method, List<Timeline>> pooled = new EnumMap<>(Method.class);
        int[] sparsityCounts = new int[IndicatorCode.values().length + 1];
        ModelVersion firstModel = null;

        for (int i = 0; i < settings.seeds(); i++) {
            long seed = settings.firstSeed() + i;
            long start = System.nanoTime();
            SeedContext context = SeedContext.build(seed, modelSettings);
            evaluateSeed(context, config, metrics, tables, pooled, sparsityCounts);
            if (firstModel == null) {
                firstModel = context.model();
            }
            LOG.info("Evaluation Seed {} fertig ({} s)", seed, (System.nanoTime() - start) / 1_000_000_000);
        }
        runtime(firstModel, config, metrics, tables);

        Path out = settings.outputDirectory();
        List<Path> files = new ArrayList<>();
        for (ResultTable table : tables.all()) {
            files.add(table.write(out, metadata));
        }
        ResultTable summary = new ResultTable("zusammenfassung.csv", "abschnitt", "gruppe", "kennzahl", "n_seeds",
                "mittelwert", "std", "min", "max");
        metrics.summaries().forEach((key, s) -> summary.add(key.section(), key.group(), key.metric(), s.n(), s.mean(),
                s.standardDeviation(), s.min(), s.max()));
        files.add(summary.write(out, metadata));
        files.add(writeMarkdown(out, SummaryReport.render(metadata, metrics, pooled, sparsityCounts)));
        return files;
    }

    private void evaluateSeed(SeedContext context, ConfigVersion config, SeedMetrics metrics, Tables tables,
                              Map<Method, List<Timeline>> pooled, int[] sparsityCounts) {
        long seed = context.seed();
        ModelVersion model = context.model();

        // H1 (a)
        double maxDeviation = RobustnessEvaluation.repeatability(RobustnessEvaluation.sample(context.test(),
                settings.repeatabilitySample(), random(seed, STREAM_REPEATABILITY)), model, config,
                settings.repeatabilityRuns());
        tables.repeatability.add(seed, Math.min(settings.repeatabilitySample(), context.test().size()),
                settings.repeatabilityRuns(), maxDeviation);
        metrics.add(H1A, "System", "max. Abweichung des Scores vom ersten Lauf", maxDeviation);

        // H1 (b) und H2-Stabilität
        RobustnessEvaluation.Result robust = RobustnessEvaluation.robustness(RobustnessEvaluation.sample(
                context.test(), settings.robustnessSample(), random(seed, STREAM_ROBUSTNESS_SAMPLE)), model, config,
                settings, random(seed, STREAM_NOISE));
        robustnessRow(seed, "System", "alle", robust.systemAll(), metrics, tables);
        robustnessRow(seed, "System", "nahe Schwelle (±" + number(settings.nearScore()) + " Punkte um "
                + number(config.getYellowThreshold()) + "/" + number(config.getRedThreshold()) + ")",
                robust.systemNear(), metrics, tables);
        robustnessRow(seed, "Ampel", "alle", robust.referenceAll(), metrics, tables);
        robustnessRow(seed, "Ampel", "nahe Schwelle (SPI/CPI/Fehlerrückstau ±"
                + number(settings.nearReferenceShare() * 100) + " %)", robust.referenceNear(), metrics, tables);

        // H2 Fidelity und Sparsamkeit
        List<IndicatorSet> testWeeks = context.histories(context.testProjects()).stream()
                .flatMap(history -> history.weeks().stream()).toList();
        double fidelity = ExplanationEvaluation.maxFidelityError(testWeeks, model, config);
        int[] sparsity = ExplanationEvaluation.sparsity(context.test(), model, config);
        List<Double> sparsityValues = new ArrayList<>();
        int[] counts = new int[sparsityCounts.length];
        for (int k : sparsity) {
            sparsityValues.add((double) k);
            counts[k]++;
            sparsityCounts[k]++;
        }
        tables.explanation.add(seed, testWeeks.size(), fidelity, robust.meanSpearman(), robust.meanTopFiveOverlap(),
                sparsity.length, Stats.mean(sparsityValues), Stats.median(sparsityValues));
        for (int k = 0; k < counts.length; k++) {
            tables.sparsity.add(seed, k, counts[k], (double) counts[k] / sparsity.length);
        }
        metrics.add(H2_FIDELITY, "Erklärung", "Fidelity max. |b0 + Σ Beiträge − Logit|", fidelity);
        metrics.add(H2_FIDELITY, "Erklärung", "Spearman Top-5 unter Rauschen", robust.meanSpearman());
        metrics.add(H2_FIDELITY, "Erklärung", "Überlappung Top-5 unter Rauschen", robust.meanTopFiveOverlap());
        metrics.add(H2_FIDELITY, "Erklärung", "Sparsamkeit: Faktoren für 80 % (Mittel)", Stats.mean(sparsityValues));
        metrics.add(H2_FIDELITY, "Erklärung", "Sparsamkeit: Faktoren für 80 % (Median)", Stats.median(sparsityValues));

        // H2 L2-Vergleich
        for (double l2 : RegularizationComparison.L2_STRENGTHS) {
            ModelVersion variant = l2 == context.modelSettings().l2Strength() ? model : context.retrain(l2);
            List<IndicatorCode> negative = ModelTrainer.negativeWeights(variant);
            tables.l2.add(seed, l2, variant.getAuc(), negative.size(),
                    negative.stream().map(Enum::name).collect(Collectors.joining(",")));
            String group = "L2 = " + number(l2);
            metrics.add(H2_L2, group, "AUC (Testbeobachtungen)", variant.getAuc());
            metrics.add(H2_L2, group, "Anzahl negativer Gewichte", negative.size());
        }

        // H3
        List<ProjectHistory> test = context.histories(context.testProjects());
        for (Method method : Method.values()) {
            List<Timeline> timelines = Detection.timelines(test, method, model, config);
            pooled.computeIfAbsent(method, m -> new ArrayList<>()).addAll(timelines);
            Detection.Result result = Detection.evaluate(timelines);
            tables.detection.add(seed, method.procedure(), method.variant(), result.problemCases(), result.detected(),
                    result.detectionRate(), result.meanLeadTime(), result.medianLeadTime(),
                    result.detectedFromTrigger(), result.detectionRateFromTrigger(),
                    result.meanLeadTimeFromTrigger(), result.medianLeadTimeFromTrigger(), result.normalProjects(),
                    result.falseAlarms(), result.falseAlarmRate(), result.affectedProjects(), result.affectedWarned(),
                    result.affectedWarnedRate());
            metrics.add(H3, method.label(), "Erkennungsrate", result.detectionRate());
            metrics.add(H3, method.label(), "Erkennungsrate ab Problembeginn", result.detectionRateFromTrigger());
            metrics.add(H3, method.label(), "mittlere Vorlaufzeit (Wochen)", result.meanLeadTime());
            metrics.add(H3, method.label(), "mittlere Vorlaufzeit ab Problembeginn (Wochen)",
                    result.meanLeadTimeFromTrigger());
            metrics.add(H3, method.label(), "mediane Vorlaufzeit (Wochen)", result.medianLeadTime());
            metrics.add(H3, method.label(), "mediane Vorlaufzeit ab Problembeginn (Wochen)",
                    result.medianLeadTimeFromTrigger());
            metrics.add(H3, method.label(), "Falschalarmrate", result.falseAlarmRate());
            metrics.add(H3, method.label(), "betroffen, nicht kritisch: gewarnt", result.affectedWarnedRate());
            for (Scenario scenario : Scenario.values()) {
                Detection.Result part = Detection.evaluate(timelines.stream()
                        .filter(timeline -> timeline.scenario() == scenario).toList());
                tables.scenarios.add(seed, method.procedure(), method.variant(), scenario.getLabel(),
                        part.problemCases(), part.detected(), part.detectionRate(), part.meanLeadTime(),
                        part.detectedFromTrigger(), part.detectionRateFromTrigger(), part.meanLeadTimeFromTrigger(),
                        part.normalProjects() + part.affectedProjects(), part.falseAlarms() + part.affectedWarned());
            }
        }

        // H4
        List<ProjectHistory> training = context.histories(context.trainingProjects());
        List<SensitivityEvaluation.ThresholdRow> thresholds = SensitivityEvaluation.thresholds(training, test, model,
                config);
        for (SensitivityEvaluation.ThresholdRow row : thresholds) {
            tables.thresholds.add(seed, row.redThreshold(), row.training().detectionRate(),
                    row.training().falseAlarmRate(), row.test().detectionRate(), row.test().falseAlarmRate(),
                    row.test().meanLeadTime(), row.test().medianLeadTime());
            String group = "Rot ab " + number(row.redThreshold());
            metrics.add(H4_THRESHOLDS, group, "Erkennungsrate", row.test().detectionRate());
            metrics.add(H4_THRESHOLDS, group, "Falschalarmrate", row.test().falseAlarmRate());
            metrics.add(H4_THRESHOLDS, group, "mittlere Vorlaufzeit (Wochen)", row.test().meanLeadTime());
        }
        SensitivityEvaluation.ThresholdRow best = SensitivityEvaluation.recommended(thresholds);
        tables.recommended.add(seed, best.redThreshold(), best.trainingScore(), best.test().detectionRate(),
                best.test().falseAlarmRate(), best.test().meanLeadTime());
        metrics.add(H4_RECOMMENDED, "Empfehlung", "Rot-Schwelle", best.redThreshold());
        metrics.add(H4_RECOMMENDED, "Empfehlung", "Training: Erkennungsrate − Falschalarmrate", best.trainingScore());
        metrics.add(H4_RECOMMENDED, "Empfehlung", "Test: Erkennungsrate", best.test().detectionRate());
        metrics.add(H4_RECOMMENDED, "Empfehlung", "Test: Falschalarmrate", best.test().falseAlarmRate());
        metrics.add(H4_RECOMMENDED, "Empfehlung", "Test: mittlere Vorlaufzeit (Wochen)", best.test().meanLeadTime());
        for (SensitivityEvaluation.FactorRow row : SensitivityEvaluation.factors(test, model, config)) {
            tables.factors.add(seed, row.code().name(), row.factor(), row.test().detectionRate(),
                    row.test().falseAlarmRate(), row.test().meanLeadTime());
            String group = row.code().getName() + " × " + number(row.factor());
            metrics.add(H4_FACTORS, group, "Erkennungsrate", row.test().detectionRate());
            metrics.add(H4_FACTORS, group, "Falschalarmrate", row.test().falseAlarmRate());
            metrics.add(H4_FACTORS, group, "mittlere Vorlaufzeit (Wochen)", row.test().meanLeadTime());
        }
    }

    private void robustnessRow(long seed, String procedure, String group, RobustnessEvaluation.Group result,
                               SeedMetrics metrics, Tables tables) {
        tables.robustness.add(seed, procedure, group, result.observations(), result.meanScoreStd(),
                result.levelChangeShare());
        String label = procedure + " – " + group;
        metrics.add(H1B, label, "Beobachtungen", result.observations());
        if (!Double.isNaN(result.meanScoreStd())) {
            metrics.add(H1B, label, "Std des Scores (Mittel je Beobachtung)", result.meanScoreStd());
        }
        metrics.add(H1B, label, "Anteil Wiederholungen mit Stufenwechsel", result.levelChangeShare());
    }

    private void runtime(ModelVersion model, ConfigVersion config, SeedMetrics metrics, Tables tables) {
        RuntimeEvaluation.Result result = RuntimeEvaluation.measure(settings.firstSeed(), settings.runtimeProjects(),
                settings.runtimeRuns(), model, config);
        for (int run = 0; run < result.millis().size(); run++) {
            tables.runtime.add(run + 1, result.projects(), result.assessments(), result.millis().get(run));
        }
        String group = result.projects() + " Projekte, " + result.assessments() + " Bewertungen";
        Stats.Summary summary = Stats.summarize(result.millis());
        metrics.add(TA08, group, "Median (ms)", result.medianMillis());
        metrics.add(TA08, group, "Minimum (ms)", summary.min());
        metrics.add(TA08, group, "Maximum (ms)", summary.max());
    }

    private List<String> metadata(ConfigVersion config) {
        List<String> lines = new ArrayList<>();
        lines.add("Frühwarnsystem - Evaluation H1-H4 und TA-08");
        lines.add("Datum: " + OffsetDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS));
        lines.add("Seeds: " + settings.firstSeed() + " bis " + (settings.firstSeed() + settings.seeds() - 1)
                + " (" + settings.seeds() + " Seeds; je Seed eigene Daten, Aufteilung und eigenes Modell)");
        lines.add(String.format(Locale.ROOT, "Modell: logistische Regression, Lernrate %s, %d Iterationen, L2 %s, "
                        + "Horizont %d Wochen, Testanteil %s (je Szenario)", modelSettings.learningRate(),
                modelSettings.iterations(), modelSettings.l2Strength(), modelSettings.horizonWeeks(),
                modelSettings.testShare()));
        lines.add("Generator: Standardeinstellungen (300 historische Projekte) mit dem jeweiligen Seed");
        String factors = config.getWeightFactors().entrySet().stream().filter(e -> e.getValue() != 1.0)
                .map(e -> e.getKey().name() + "=" + e.getValue()).collect(Collectors.joining(", "));
        lines.add(String.format(Locale.ROOT, "Konfiguration: Gelb ab %s, Rot ab %s, Trend %d Wochen / %s Punkte, "
                        + "Gewichtsfaktoren %s", config.getYellowThreshold(), config.getRedThreshold(),
                config.getTrendWeeks(), config.getTrendMinIncrease(), factors.isEmpty() ? "alle 1.0" : factors));
        lines.add(String.format(Locale.ROOT, "Evaluation: H1a %d Beobachtungen x %d, H1b/H2 %d Beobachtungen x %d, "
                        + "Rauschen +-%s (multiplikativ, gleichverteilt), nahe: +-%s Punkte bzw. +-%s relativ, "
                        + "TA-08 %d Projekte x %d Laeufe", settings.repeatabilitySample(), settings.repeatabilityRuns(),
                settings.robustnessSample(), settings.robustnessRuns(), settings.noise(), settings.nearScore(),
                settings.nearReferenceShare(), settings.runtimeProjects(), settings.runtimeRuns()));
        lines.add("Git-Commit: " + GitInfo.describe());
        return lines;
    }

    private static Path writeMarkdown(Path directory, String content) {
        Path file = directory.resolve("zusammenfassung.md");
        try {
            Files.createDirectories(directory);
            Files.writeString(file, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Schreiben von " + file + " fehlgeschlagen", e);
        }
        return file;
    }

    private static Random random(long seed, long stream) {
        return new Random(seed * 1_000_003L + stream);
    }

    static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value)
                : String.format(Locale.GERMAN, "%s", value).replace('.', ',');
    }

    /** Die Ergebnistabellen je Seed. */
    private static final class Tables {
        final ResultTable repeatability = new ResultTable("h1_wiederholbarkeit.csv", "seed", "beobachtungen",
                "wiederholungen", "max_abweichung_score");
        final ResultTable robustness = new ResultTable("h1_robustheit.csv", "seed", "verfahren", "gruppe",
                "beobachtungen", "mittlere_std_score", "anteil_stufenwechsel");
        final ResultTable explanation = new ResultTable("h2_erklaerung.csv", "seed", "bewertungen_fidelity",
                "fidelity_max_abweichung", "spearman_top5", "ueberlappung_top5", "beobachtungen_sparsamkeit",
                "sparsamkeit_mittel", "sparsamkeit_median");
        final ResultTable sparsity = new ResultTable("h2_sparsamkeit_verteilung.csv", "seed", "faktoren_fuer_80",
                "anzahl", "anteil");
        final ResultTable l2 = new ResultTable("h2_l2.csv", "seed", "l2", "auc", "anzahl_negative_gewichte",
                "negative_gewichte");
        final ResultTable detection = new ResultTable("h3_erkennung.csv", "seed", "verfahren", "variante",
                "problemfaelle", "erkannt", "erkennungsrate", "mittlere_vorlaufzeit", "median_vorlaufzeit",
                "erkannt_ab_trigger", "erkennungsrate_ab_trigger", "mittlere_vorlaufzeit_ab_trigger",
                "median_vorlaufzeit_ab_trigger", "normal_projekte", "falschalarme", "falschalarmrate", "betroffen_nicht_kritisch", "betroffen_gewarnt",
                "anteil_betroffen_gewarnt");
        final ResultTable scenarios = new ResultTable("h3_szenarien.csv", "seed", "verfahren", "variante", "szenario",
                "problemfaelle", "erkannt", "erkennungsrate", "mittlere_vorlaufzeit", "erkannt_ab_trigger",
                "erkennungsrate_ab_trigger", "mittlere_vorlaufzeit_ab_trigger", "projekte_ohne_kritische_woche",
                "davon_gewarnt");
        final ResultTable thresholds = new ResultTable("h4_schwellen.csv", "seed", "rot_schwelle",
                "training_erkennungsrate", "training_falschalarmrate", "test_erkennungsrate", "test_falschalarmrate",
                "test_mittlere_vorlaufzeit", "test_median_vorlaufzeit");
        final ResultTable recommended = new ResultTable("h4_empfehlung.csv", "seed", "rot_schwelle",
                "training_erkennung_minus_falschalarm", "test_erkennungsrate", "test_falschalarmrate",
                "test_mittlere_vorlaufzeit");
        final ResultTable factors = new ResultTable("h4_faktoren.csv", "seed", "indikator", "faktor",
                "test_erkennungsrate", "test_falschalarmrate", "test_mittlere_vorlaufzeit");
        final ResultTable runtime = new ResultTable("ta08_laufzeit.csv", "lauf", "projekte", "bewertungen",
                "millisekunden");

        List<ResultTable> all() {
            return List.of(repeatability, robustness, explanation, sparsity, l2, detection, scenarios, thresholds,
                    recommended, factors, runtime);
        }
    }
}
