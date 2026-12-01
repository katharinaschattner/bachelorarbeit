package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.evaluation.SeedContext.ProjectHistory;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * H4 – Sensitivität der konfigurierbaren Parameter (Konzept Abschnitt 10).
 * <p>
 * Umsetzung TA-11 und FA-07: Rot-Schwelle 50–90 in 5er-Schritten (Gelb 40) sowie Gewichtsfaktoren 0,5 / 1,0 / 1,5 je
 * Indikator einzeln variiert. Kennzahlen je Konfiguration: Erkennungsrate (Rot strikt vor criticalWeek),
 * Falschalarmrate und mittlere Vorlaufzeit auf den Testprojekten. Eine „empfohlene“ Rot-Schwelle wird nur auf den
 * Trainingsprojekten gewählt (größte Differenz Erkennungsrate − Falschalarmrate, bei Gleichstand die niedrigere
 * Schwelle) und dann auf den Testprojekten gemessen.
 */
public final class SensitivityEvaluation {

    public static final double YELLOW_THRESHOLD = 40;
    public static final double[] FACTORS = {0.5, 1.0, 1.5};

    /** Kennzahlen einer Rot-Schwelle auf Trainings- und Testprojekten. */
    public record ThresholdRow(double redThreshold, Detection.Result training, Detection.Result test) {

        double trainingScore() {
            return training.detectionRate() - training.falseAlarmRate();
        }
    }

    /** Kennzahlen eines variierten Gewichtsfaktors (Testprojekte, Rot ab der Standardschwelle). */
    public record FactorRow(IndicatorCode code, double factor, Detection.Result test) {
    }

    private SensitivityEvaluation() {
    }

    public static List<ThresholdRow> thresholds(List<ProjectHistory> training, List<ProjectHistory> test,
                                                ModelVersion model, ConfigVersion base) {
        Map<String, List<Double>> trainingScores = scores(training, model, base.getWeightFactors());
        Map<String, List<Double>> testScores = scores(test, model, base.getWeightFactors());
        List<ThresholdRow> rows = new ArrayList<>();
        for (int red = 50; red <= 90; red += 5) {
            double threshold = red;
            rows.add(new ThresholdRow(threshold,
                    Detection.evaluate(Detection.systemTimelines(training, trainingScores, score -> score >= threshold)),
                    Detection.evaluate(Detection.systemTimelines(test, testScores, score -> score >= threshold))));
        }
        return rows;
    }

    /** Auf den Trainingsprojekten gewählte Rot-Schwelle. */
    public static ThresholdRow recommended(List<ThresholdRow> rows) {
        ThresholdRow best = rows.getFirst();
        for (ThresholdRow row : rows) {
            if (row.trainingScore() > best.trainingScore() + 1e-12) {
                best = row;
            }
        }
        return best;
    }

    public static List<FactorRow> factors(List<ProjectHistory> test, ModelVersion model, ConfigVersion base) {
        List<FactorRow> rows = new ArrayList<>();
        for (IndicatorCode code : IndicatorCode.values()) {
            for (double factor : FACTORS) {
                Map<IndicatorCode, Double> factors = new HashMap<>(base.getWeightFactors());
                factors.put(code, factor);
                ConfigVersion variant = new ConfigVersion(Instant.EPOCH, "Evaluation", base.getYellowThreshold(),
                        base.getRedThreshold(), base.getTrendWeeks(), base.getTrendMinIncrease(), factors);
                rows.add(new FactorRow(code, factor, Detection.evaluate(Detection.timelines(test,
                        Detection.Method.SYSTEM_RED, model, variant))));
            }
        }
        return rows;
    }

    private static Map<String, List<Double>> scores(List<ProjectHistory> histories, ModelVersion model,
                                                    Map<IndicatorCode, Double> factors) {
        Map<String, List<Double>> scores = new HashMap<>();
        for (ProjectHistory history : histories) {
            List<Double> projectScores = new ArrayList<>();
            for (IndicatorSet set : history.weeks()) {
                projectScores.add(RiskScorer.assess(model, factors, set).score());
            }
            scores.put(history.projectId(), projectScores);
        }
        return scores;
    }
}
