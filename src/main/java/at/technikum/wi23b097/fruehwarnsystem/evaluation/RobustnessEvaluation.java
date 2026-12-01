package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ReferenceLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;
import at.technikum.wi23b097.fruehwarnsystem.reference.ReferenceProcedure;
import at.technikum.wi23b097.fruehwarnsystem.scoring.FactorContribution;
import at.technikum.wi23b097.fruehwarnsystem.scoring.Observation;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskAssessment;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * H1 (a) Wiederholbarkeit, H1 (b) Robustheit gegenüber Messrauschen und H2-Stabilität der Erklärung.
 * <p>
 * Umsetzung TA-11 (Konzept Abschnitt 10):
 * <ul>
 *     <li>(a) Dieselbe Beobachtung wird mehrfach bewertet; jede Wiederholung muss exakt denselben Score liefern
 *     (FA-06).</li>
 *     <li>(b) Die Rohwerte der Indikatoren werden je Wiederholung multiplikativ mit gleichverteiltem Rauschen
 *     (±{@code noise}) gestört. Gemessen werden die Standardabweichung des Scores und der Anteil der Wiederholungen
 *     mit anderer Stufe als ohne Störung – für das System und das Ampelverfahren, zusätzlich getrennt für
 *     Beobachtungen nahe an einer Schwelle.</li>
 *     <li>H2-Stabilität unter derselben Störung: Spearman-Rangkorrelation der ursprünglichen Top-5-Faktoren
 *     (Reihenfolge dieser Faktoren mit und ohne Störung) und Überlappung der Top-5-Mengen.</li>
 * </ul>
 */
public final class RobustnessEvaluation {

    /**
     * Ergebnis einer Gruppe.
     *
     * @param meanScoreStd     mittlere Standardabweichung des Scores je Beobachtung ({@code NaN} beim Ampelverfahren)
     * @param levelChangeShare Anteil der gestörten Wiederholungen mit anderer Stufe als ohne Störung
     */
    public record Group(int observations, double meanScoreStd, double levelChangeShare) {
    }

    /** Ergebnis von H1 (b) und der H2-Stabilität. */
    public record Result(Group systemAll, Group systemNear, Group referenceAll, Group referenceNear,
                         double meanSpearman, double meanTopFiveOverlap) {
    }

    private RobustnessEvaluation() {
    }

    /**
     * H1 (a): größte absolute Abweichung eines wiederholten Scores vom ersten Lauf (exakter Vergleich; eine über
     * Mittelwerte berechnete Standardabweichung wäre durch Rundung der Summation nicht genau 0).
     */
    public static double repeatability(List<Observation> sample, ModelVersion model, ConfigVersion config, int runs) {
        double max = 0;
        for (Observation observation : sample) {
            double first = RiskScorer.assess(model, config.getWeightFactors(), observation.indicators()).score();
            for (int r = 1; r < runs; r++) {
                double score = RiskScorer.assess(model, config.getWeightFactors(), observation.indicators()).score();
                max = Math.max(max, Math.abs(score - first));
            }
        }
        return max;
    }

    /** H1 (b) und H2-Stabilität. */
    public static Result robustness(List<Observation> sample, ModelVersion model, ConfigVersion config,
                                    EvaluationSettings settings, Random random) {
        Accumulator systemAll = new Accumulator();
        Accumulator systemNear = new Accumulator();
        Accumulator referenceAll = new Accumulator();
        Accumulator referenceNear = new Accumulator();
        List<Double> spearman = new ArrayList<>();
        List<Double> overlap = new ArrayList<>();
        Map<IndicatorCode, Double> factors = config.getWeightFactors();

        for (Observation observation : sample) {
            IndicatorSet base = observation.indicators();
            RiskAssessment baseRisk = RiskScorer.assess(model, factors, base);
            WarningLevel baseLevel = config.levelFor(baseRisk.score());
            ReferenceLevel baseReference = ReferenceProcedure.classify(base);
            boolean nearSystem = nearSystemThreshold(baseRisk.score(), config, settings.nearScore());
            boolean nearReference = nearReferenceThreshold(base, settings.nearReferenceShare());
            List<IndicatorCode> baseTop = topCodes(baseRisk);

            double[] scores = new double[settings.robustnessRuns()];
            int systemChanges = 0;
            int referenceChanges = 0;
            for (int r = 0; r < settings.robustnessRuns(); r++) {
                IndicatorSet perturbed = perturb(base, settings.noise(), random);
                RiskAssessment risk = RiskScorer.assess(model, factors, perturbed);
                scores[r] = risk.score();
                systemChanges += config.levelFor(risk.score()) != baseLevel ? 1 : 0;
                referenceChanges += ReferenceProcedure.classify(perturbed) != baseReference ? 1 : 0;
                if (baseTop.size() >= 2) {
                    List<IndicatorCode> top = topCodes(risk);
                    spearman.add(spearmanOfTop(baseTop, risk));
                    Set<IndicatorCode> common = new HashSet<>(baseTop);
                    common.retainAll(top);
                    overlap.add((double) common.size() / baseTop.size());
                }
            }
            double std = Stats.populationStandardDeviation(scores);
            systemAll.add(std, systemChanges, settings.robustnessRuns());
            referenceAll.add(Double.NaN, referenceChanges, settings.robustnessRuns());
            if (nearSystem) {
                systemNear.add(std, systemChanges, settings.robustnessRuns());
            }
            if (nearReference) {
                referenceNear.add(Double.NaN, referenceChanges, settings.robustnessRuns());
            }
        }
        return new Result(systemAll.group(), systemNear.group(), referenceAll.group(), referenceNear.group(),
                Stats.mean(spearman), Stats.mean(overlap));
    }

    /** Multipliziert jeden vorhandenen Rohwert mit einem Faktor aus [1 − noise, 1 + noise]. */
    public static IndicatorSet perturb(IndicatorSet set, double noise, Random random) {
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
        for (IndicatorCode code : IndicatorCode.values()) {
            IndicatorValue value = set.get(code);
            double factor = 1 + (2 * random.nextDouble() - 1) * noise;
            values.put(code, value.value() == null ? value : new IndicatorValue(code, value.value() * factor,
                    value.status(), value.notes(), value.detail()));
        }
        return new IndicatorSet(set.projectId(), set.week(), values);
    }

    static boolean nearSystemThreshold(double score, ConfigVersion config, double distance) {
        return Math.abs(score - config.getYellowThreshold()) <= distance
                || Math.abs(score - config.getRedThreshold()) <= distance;
    }

    /** Nahe an einer Ampelschwelle: SPI, CPI oder Fehlerrückstau liegt relativ höchstens {@code share} daneben. */
    static boolean nearReferenceThreshold(IndicatorSet set, double share) {
        ReferenceProcedure.Thresholds t = ReferenceProcedure.Thresholds.DEFAULT;
        return near(set.get(IndicatorCode.SPI).value(), share, t.redSpi(), t.yellowSpi())
                || near(set.get(IndicatorCode.CPI).value(), share, t.redCpi(), t.yellowCpi())
                || near(set.get(IndicatorCode.DEFECT_BACKLOG).value(), share, t.redDefectBacklog(),
                t.yellowDefectBacklog());
    }

    private static boolean near(Double value, double share, double... thresholds) {
        if (value == null) {
            return false;
        }
        for (double threshold : thresholds) {
            if (Math.abs(value / threshold - 1) <= share) {
                return true;
            }
        }
        return false;
    }

    private static List<IndicatorCode> topCodes(RiskAssessment risk) {
        return risk.topFactors(RiskAssessment.STANDARD_FACTORS).stream().map(FactorContribution::code).toList();
    }

    /** Spearman der ursprünglichen Top-Faktoren: Rang ohne Störung (1…k) vs. Rang dieser Faktoren mit Störung. */
    static double spearmanOfTop(List<IndicatorCode> baseTop, RiskAssessment perturbed) {
        List<IndicatorCode> order = new ArrayList<>(baseTop);
        order.sort(Comparator.comparingDouble((IndicatorCode code) ->
                -Math.abs(perturbed.contributions().get(code.ordinal()).contribution())).thenComparing(code -> code));
        int[] baseRanks = new int[baseTop.size()];
        int[] perturbedRanks = new int[baseTop.size()];
        for (int i = 0; i < baseTop.size(); i++) {
            baseRanks[i] = i + 1;
            perturbedRanks[i] = order.indexOf(baseTop.get(i)) + 1;
        }
        return Stats.spearman(baseRanks, perturbedRanks);
    }

    /** Zufällige Stichprobe ohne Zurücklegen (oder alle, wenn weniger vorhanden). */
    public static <T> List<T> sample(List<T> items, int size, Random random) {
        List<T> copy = new ArrayList<>(items);
        Collections.shuffle(copy, random);
        return copy.subList(0, Math.min(size, copy.size()));
    }

    private static final class Accumulator {
        private final List<Double> stds = new ArrayList<>();
        private long changes;
        private long runs;
        private int observations;

        void add(double std, int levelChanges, int repetitions) {
            if (!Double.isNaN(std)) {
                stds.add(std);
            }
            changes += levelChanges;
            runs += repetitions;
            observations++;
        }

        Group group() {
            return new Group(observations, stds.isEmpty() ? Double.NaN : Stats.mean(stds),
                    runs == 0 ? Double.NaN : (double) changes / runs);
        }
    }
}
