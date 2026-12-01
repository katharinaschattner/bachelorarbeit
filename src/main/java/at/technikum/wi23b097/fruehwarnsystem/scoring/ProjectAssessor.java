package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.alert.TrendDetector;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ReferenceLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.reference.ReferenceProcedure;

import java.util.ArrayList;
import java.util.List;

/**
 * Bewertet den Verlauf eines Projekts Woche für Woche: Risikowert, Warnstufe, Trend-Kennzeichen und daneben das
 * Referenzverfahren.
 * <p>
 * Umsetzung FA-03, FA-05, FA-06 (rein rechnend, deterministisch), TA-11 (Referenzverfahren je Woche).
 */
public final class ProjectAssessor {

    /** Ergebnis einer Woche. */
    public record WeekAssessment(RiskAssessment risk, WarningLevel level, boolean trend, ReferenceLevel reference) {
    }

    private ProjectAssessor() {
    }

    /** @param sets Indikatoren eines Projekts in Wochenreihenfolge */
    public static List<WeekAssessment> assess(List<IndicatorSet> sets, ModelVersion model, ConfigVersion config) {
        List<WeekAssessment> result = new ArrayList<>();
        List<Double> scores = new ArrayList<>();
        for (IndicatorSet set : sets) {
            RiskAssessment risk = RiskScorer.assess(model, config.getWeightFactors(), set);
            scores.add(risk.score());
            boolean trend = TrendDetector.isRising(scores, config.getTrendWeeks(), config.getTrendMinIncrease());
            result.add(new WeekAssessment(risk, config.levelFor(risk.score()), trend, ReferenceProcedure.classify(set)));
        }
        return result;
    }
}
