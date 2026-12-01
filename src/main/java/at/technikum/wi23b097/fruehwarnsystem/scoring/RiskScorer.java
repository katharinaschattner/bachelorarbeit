package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.domain.IndicatorParameter;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Bewertet ein Projekt in einer Woche mit einer Modellversion (Konzept 5.2 und 5.3).
 * <p>
 * Umsetzung FA-06 (gleiche Eingaben + gleiches Modell → gleiches Ergebnis), FA-08, TA-04 und TA-03:
 * <ol>
 *     <li>zᵢ = (risikoorientierter Wert − Mittelwert) / Standardabweichung; nicht bewertbar → zᵢ = 0.</li>
 *     <li>Beitrag cᵢ = w'ᵢ · zᵢ mit w'ᵢ = Faktorᵢ · wᵢ (Konzept 5.4); Logit = b0 + Σ cᵢ (exakt, Fidelity = 1);
 *     Score = 100 · σ(Logit).</li>
 *     <li>Risikopunkte je Faktor: cᵢ × (Score − Basiswert) / (Logit − b0), Basiswert = 100 · σ(b0). Die Punkte
 *     haben das Vorzeichen des Beitrags und summieren sich exakt zu Score − Basiswert; ist Logit = b0, sind alle
 *     Punkte 0.</li>
 * </ol>
 */
public final class RiskScorer {

    private RiskScorer() {
    }

    /** Bewertung mit den gelernten Gewichten (alle Gewichtsfaktoren 1). */
    public static RiskAssessment assess(ModelVersion model, IndicatorSet indicators) {
        return assess(model, Map.of(), indicators);
    }

    /**
     * Bewertung mit fachlich angepassten Gewichten w'ᵢ = Faktorᵢ · wᵢ (Konzept 5.4, FA-07); fehlt ein Faktor, gilt 1.
     */
    public static RiskAssessment assess(ModelVersion model, Map<IndicatorCode, Double> weightFactors,
                                        IndicatorSet indicators) {
        double intercept = model.getIntercept();
        double[] weights = new double[IndicatorCode.values().length];
        for (IndicatorCode code : IndicatorCode.values()) {
            weights[code.ordinal()] = weightFactors.getOrDefault(code, 1.0) * model.parameter(code).getWeight();
        }
        double logit = intercept;
        double[] z = new double[IndicatorCode.values().length];
        double[] contributions = new double[z.length];
        for (IndicatorCode code : IndicatorCode.values()) {
            IndicatorParameter parameter = model.parameter(code);
            int j = code.ordinal();
            z[j] = Standardizer.z(indicators.get(code), parameter.getMean(), parameter.getStandardDeviation());
            contributions[j] = weights[j] * z[j];
            logit += contributions[j];
        }

        double score = 100 * LogisticRegression.sigmoid(logit);
        double baseScore = 100 * LogisticRegression.sigmoid(intercept);
        double deviation = logit - intercept;
        double pointsPerLogit = deviation == 0 ? 0 : (score - baseScore) / deviation;

        List<FactorContribution> factors = new ArrayList<>();
        for (IndicatorCode code : IndicatorCode.values()) {
            int j = code.ordinal();
            IndicatorValue value = indicators.get(code);
            double points = contributions[j] * pointsPerLogit;
            factors.add(new FactorContribution(value, z[j], weights[j], weightFactors.getOrDefault(code, 1.0),
                    contributions[j], points));
        }
        return new RiskAssessment(indicators.projectId(), indicators.week(), model.getId(), intercept, logit, score,
                baseScore, factors);
    }
}
