package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Erklärungstext einer Bewertung in fachlicher Sprache (Konzept 5.3, Standardansicht).
 * <p>
 * Umsetzung FA-10 (höchstens 5 Faktoren, fachliche Bezeichnungen, Richtung, Rohwert, „erklärt X % der
 * Abweichung vom Basiswert“), TA-04 (keine Bewertung ohne Erklärung), TA-03 (nicht bewertbare Indikatoren
 * werden ausdrücklich genannt, die Bewertung als unsicher markiert) und FA-21 (Hinweise zu ersetzten Werten).
 */
public final class ExplanationFormatter {

    private static final Locale GERMAN = Locale.GERMANY;

    private ExplanationFormatter() {
    }

    public static String format(RiskAssessment assessment) {
        StringBuilder text = new StringBuilder();
        text.append(String.format(GERMAN, "Projekt %s, Woche %d: Risikowert %s von 100 (Basiswert %s)%s.%n",
                assessment.projectId(), assessment.week(), ScoreFormat.text(assessment.score()),
                ScoreFormat.text(assessment.baseScore()),
                assessment.uncertain() ? " – Bewertung unsicher" : ""));

        List<FactorContribution> top = assessment.topFactors(RiskAssessment.STANDARD_FACTORS);
        text.append(String.format(GERMAN, "Die %d wichtigsten Einflussfaktoren erklären %.0f %% der Abweichung "
                + "vom Basiswert:%n", top.size(), 100 * assessment.explainedShare(top)));
        for (int i = 0; i < top.size(); i++) {
            FactorContribution factor = top.get(i);
            String weightNote = factor.weightNote() == null ? "" : "; " + factor.weightNote();
            text.append(String.format(GERMAN, "%d. %s: %s (%+.1f Risikopunkte%s)%n", i + 1, describe(factor),
                    factor.direction().getLabel(), factor.riskPoints(), weightNote));
        }

        List<FactorContribution> switchedOff = assessment.contributions().stream()
                .filter(FactorContribution::switchedOff).toList();
        if (!switchedOff.isEmpty()) {
            text.append("Per Konfiguration ausgeschaltet (Gewichtsfaktor 0, ohne Beitrag): ");
            text.append(String.join("; ", switchedOff.stream().map(factor -> factor.code().getName()).toList()));
            text.append(System.lineSeparator());
        }

        List<FactorContribution> notAssessable = assessment.notAssessable();
        if (!notAssessable.isEmpty()) {
            text.append("Nicht bewertbar (ohne Beitrag, daher Bewertung unsicher): ");
            text.append(String.join("; ", notAssessable.stream()
                    .map(factor -> factor.code().getName() + " – " + factor.indicator().status().getLabel())
                    .toList()));
            text.append(System.lineSeparator());
        }

        Set<String> notes = new LinkedHashSet<>();
        top.forEach(factor -> notes.addAll(factor.indicator().notes()));
        notAssessable.forEach(factor -> notes.addAll(factor.indicator().notes()));
        if (!notes.isEmpty()) {
            text.append("Hinweise zu den Daten: ").append(String.join("; ", notes)).append(System.lineSeparator());
        }
        return text.toString().stripTrailing();
    }

    /**
     * Fachliche Bezeichnung mit Rohwert, z. B. „Terminverzug – Terminleistung 0,74 (74 % des geplanten
     * Fortschritts)“; bei senkenden Faktoren ohne Risikobezeichnung, z. B. „Kostenleistung 1,06 (…)“.
     */
    static String describe(FactorContribution factor) {
        IndicatorValue value = factor.indicator();
        IndicatorCode code = factor.code();
        String detail = value.detail() == null ? "" : "; " + value.detail();
        String measured = code.getName() + " " + formatValue(code, value.value()) + detail;
        return factor.direction() == FactorContribution.Direction.INCREASES
                ? code.getRiskLabel() + " – " + measured
                : measured;
    }

    /**
     * Rohwert mit Einheit bzw. verständlicher Formulierung (FA-10), z. B. „10,7-fach der Ausgangsbasis“ beim
     * Fehlerrückstau oder „+4,0 Prozentpunkte (Budgetverbrauch minus Fortschritt)“ bei BURN.
     */
    public static String formatValue(IndicatorCode code, double value) {
        return switch (code) {
            case SPI -> String.format(GERMAN, "%.2f (%.0f %% des geplanten Fortschritts)", value, 100 * value);
            case SPI_TREND -> String.format(GERMAN, "%+.1f Prozentpunkte je Woche", 100 * value);
            case CPI -> String.format(GERMAN, "%.2f (Fortschrittswert %.0f %% der Kosten)", value, 100 * value);
            case BURN -> String.format(GERMAN, "%+.1f Prozentpunkte (Budgetverbrauch minus Fortschritt)", 100 * value);
            case DEFECT_BACKLOG -> String.format(GERMAN, "%.1f-fach der Ausgangsbasis", value);
            case DEFECT_NET -> String.format(GERMAN, "%+.1f Fehler je Woche (netto)", value);
            case SCOPE_CHANGE -> String.format(GERMAN, "%.0f Änderungsanforderungen in 4 Wochen", value);
            case ROLE_LOAD -> String.format(GERMAN, "%.0f %% Auslastung", 100 * value);
        };
    }
}
