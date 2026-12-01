package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.scoring.FactorContribution;
import at.technikum.wi23b097.fruehwarnsystem.scoring.Observation;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskAssessment;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * H2 – Erklärungsqualität: Fidelity und Sparsamkeit (Konzept Abschnitt 10).
 * <p>
 * Umsetzung TA-11 und FA-08: Fidelity = größte Abweichung |b0 + Σ Beiträge − Logit|; Sparsamkeit = Anzahl der
 * betragsmäßig größten Faktoren, die zusammen mindestens 80 % der absoluten Beiträge erklären.
 */
public final class ExplanationEvaluation {

    static final double SPARSITY_SHARE = 0.8;

    private ExplanationEvaluation() {
    }

    /** Größte Abweichung zwischen b0 + Σ Beiträge und dem Logit über alle übergebenen Bewertungen. */
    public static double maxFidelityError(Collection<IndicatorSet> sets, ModelVersion model, ConfigVersion config) {
        double max = 0;
        for (IndicatorSet set : sets) {
            RiskAssessment risk = RiskScorer.assess(model, config.getWeightFactors(), set);
            double sum = risk.intercept() + risk.contributions().stream()
                    .mapToDouble(FactorContribution::contribution).sum();
            max = Math.max(max, Math.abs(sum - risk.logit()));
        }
        return max;
    }

    /** Sparsamkeit je Beobachtung (0, wenn alle Beiträge 0 sind). */
    public static int[] sparsity(List<Observation> observations, ModelVersion model, ConfigVersion config) {
        int[] result = new int[observations.size()];
        for (int i = 0; i < observations.size(); i++) {
            RiskAssessment risk = RiskScorer.assess(model, config.getWeightFactors(), observations.get(i).indicators());
            result[i] = factorsFor(risk.contributions().stream().mapToDouble(FactorContribution::contribution).toArray(),
                    SPARSITY_SHARE);
        }
        return result;
    }

    /** Anzahl der größten |Beiträge|, die zusammen mindestens {@code share} der Summe aller |Beiträge| ergeben. */
    static int factorsFor(double[] contributions, double share) {
        double[] absolute = Arrays.stream(contributions).map(Math::abs).sorted().toArray();
        double total = Arrays.stream(absolute).sum();
        if (total == 0) {
            return 0;
        }
        double cumulative = 0;
        int count = 0;
        for (int i = absolute.length - 1; i >= 0; i--) {
            cumulative += absolute[i];
            count++;
            if (cumulative >= share * total - 1e-12) {
                return count;
            }
        }
        return count;
    }
}
