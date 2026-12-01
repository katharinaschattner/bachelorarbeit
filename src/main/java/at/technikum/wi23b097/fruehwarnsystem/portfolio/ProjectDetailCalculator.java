package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.domain.DataQualityFlag;
import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ExplanationFormatter;
import at.technikum.wi23b097.fruehwarnsystem.scoring.FactorContribution;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskAssessment;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Rein rechnende Logik der Projektdetailansicht (ohne Oberfläche und Datenbank, daher unit-testbar).
 * <p>
 * Umsetzung FA-05 (Verlauf), FA-08/FA-10 (Beiträge, Standardansicht und alle Faktoren), FA-17 (teilw., Abgleich
 * mit dem Risikoregister), FA-21 (ersetzte und fehlende Werte der Woche) und TA-03 (nicht bewertbare Indikatoren).
 */
public final class ProjectDetailCalculator {

    /** Ab dieser Abweichung (in Stufen) wird der Abgleich mit dem Risikoregister markiert (Konzept Abschnitt 6). */
    public static final int REGISTER_DEVIATION_LEVELS = 2;

    /**
     * Ein Punkt im Score-Verlauf.
     *
     * @param alertLevel   höchste Stufe eines Alerts dieser Woche oder {@code null}
     * @param manualRating Eintrag im Risikoregister dieser Woche oder {@code null} (nicht gepflegt)
     */
    public record HistoryPoint(int week, double score, WarningLevel level, boolean trend, WarningLevel alertLevel,
                               ManualRiskRating manualRating) {
    }

    /**
     * Beitrag eines Indikators in fachlicher Darstellung.
     *
     * @param label      fachliche Bezeichnung (bei erhöhendem Beitrag die Risikobezeichnung, z. B. „Terminverzug“)
     * @param valueText  Rohwert, „–“ wenn nicht bewertbar
     * @param points     Risikopunkte (mit Vorzeichen)
     * @param direction  „erhöht das Risiko“, „senkt das Risiko“, „ohne Einfluss“ oder „nicht bewertbar“
     */
    public record FactorRow(IndicatorCode code, String label, String valueText, double points, double contribution,
                            String direction, String status, String notes, boolean assessable) {
    }

    /** Indikator in fachlicher Darstellung (Tabelle „Indikatoren“). */
    public record IndicatorRow(IndicatorCode code, String name, String riskLabel, String valueText, String status,
                               String notes) {
    }

    /**
     * Abgleich Systemstufe vs. manuelle Einschätzung (FA-17).
     *
     * @param manual        manuelle Einschätzung der gewählten Woche oder {@code null} („nicht gepflegt“)
     * @param levelDistance Abstand in Stufen (0–2) oder {@code null} ohne manuelle Einschätzung
     * @param deviates      {@code true} bei einer Abweichung von mindestens {@value #REGISTER_DEVIATION_LEVELS} Stufen
     */
    public record RegisterComparison(ManualRiskRating manual, WarningLevel system, Integer levelDistance,
                                     boolean deviates) {
    }

    private ProjectDetailCalculator() {
    }

    /** Alle Beiträge, betragsmäßig absteigend; nicht bewertbare Indikatoren am Ende (FA-08, TA-03). */
    public static List<FactorRow> factorRows(RiskAssessment risk) {
        return risk.contributions().stream()
                .sorted(Comparator.comparing((FactorContribution factor) -> !factor.assessable())
                        .thenComparing(factor -> -Math.abs(factor.contribution()))
                        .thenComparing(FactorContribution::code))
                .map(ProjectDetailCalculator::factorRow)
                .toList();
    }

    /** Die höchstens 5 Faktoren der Standardansicht (FA-10), wie im Erklärungstext. */
    public static List<FactorRow> topFactorRows(RiskAssessment risk) {
        return risk.topFactors(RiskAssessment.STANDARD_FACTORS).stream().map(ProjectDetailCalculator::factorRow).toList();
    }

    private static FactorRow factorRow(FactorContribution factor) {
        IndicatorValue value = factor.indicator();
        IndicatorCode code = factor.code();
        boolean increases = factor.direction() == FactorContribution.Direction.INCREASES;
        String direction = !factor.assessable() ? "nicht bewertbar"
                : factor.switchedOff() ? "per Konfiguration ausgeschaltet" : factor.direction().getLabel();
        String notes = String.join("; ", value.notes());
        if (factor.weightNote() != null && !factor.switchedOff()) {
            notes = notes.isEmpty() ? factor.weightNote() : factor.weightNote() + "; " + notes;
        }
        return new FactorRow(code, increases ? code.getRiskLabel() : code.getName(), valueText(value),
                factor.riskPoints(), factor.contribution(), direction, value.status().getLabel(), notes,
                factor.assessable());
    }

    /** Indikatoren in Konzeptreihenfolge mit Rohwert, Status und Hinweisen (Tabelle „Indikatoren“). */
    public static List<IndicatorRow> indicatorRows(IndicatorSet set) {
        return set.values().values().stream()
                .map(value -> {
                    String notes = String.join("; ", value.notes());
                    if (value.detail() != null) {
                        notes = notes.isEmpty() ? value.detail() : value.detail() + "; " + notes;
                    }
                    return new IndicatorRow(value.code(), value.code().getName(), value.code().getRiskLabel(),
                            valueText(value), value.status().getLabel(), notes);
                })
                .toList();
    }

    /** Ersetzte und fehlende Werte des Wochenstands, z. B. „bisherige Kosten ersetzt: …“ (FA-21). */
    public static List<String> qualityFlags(WeeklySnapshot snapshot) {
        return snapshot.getQualityFlags().stream()
                .map(ProjectDetailCalculator::describe)
                .toList();
    }

    private static String describe(DataQualityFlag flag) {
        return flag.getField().getLabel() + " " + flag.getType().getLabel() + ": " + flag.getMessage();
    }

    /** Abgleich mit dem Risikoregister: niedrig/mittel/hoch gegenüber Grün/Gelb/Rot (FA-17). */
    public static RegisterComparison compare(ManualRiskRating manual, WarningLevel system) {
        if (manual == null) {
            return new RegisterComparison(null, system, null, false);
        }
        int distance = Math.abs(manual.ordinal() - system.ordinal());
        return new RegisterComparison(manual, system, distance, distance >= REGISTER_DEVIATION_LEVELS);
    }

    /**
     * Score-Verlauf bis einschließlich der gewählten Woche mit Alert- und Trend-Markierung (FA-05) und dem Eintrag im
     * Risikoregister je Woche (FA-17).
     *
     * @param manualRatings Eintrag im Risikoregister je Woche; fehlt die Woche oder ist der Wert {@code null}, ist
     *                      das Register nicht gepflegt
     */
    public static List<HistoryPoint> history(List<Assessment> assessments, Collection<Alert> alerts,
                                             Map<Integer, ManualRiskRating> manualRatings, int untilWeek) {
        return assessments.stream()
                .filter(assessment -> assessment.getWeek() <= untilWeek)
                .sorted(Comparator.comparingInt(Assessment::getWeek))
                .map(assessment -> new HistoryPoint(assessment.getWeek(), assessment.getScore(), assessment.getLevel(),
                        assessment.isTrend(), alerts.stream()
                        .filter(alert -> alert.getWeek() == assessment.getWeek())
                        .map(Alert::getLevel)
                        .max(Comparator.naturalOrder())
                        .orElse(null), manualRatings.get(assessment.getWeek())))
                .toList();
    }

    private static String valueText(IndicatorValue value) {
        return value.value() == null ? "–" : ExplanationFormatter.formatValue(value.code(), value.value());
    }
}
