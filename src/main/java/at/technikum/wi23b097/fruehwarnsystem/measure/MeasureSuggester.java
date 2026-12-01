package at.technikum.wi23b097.fruehwarnsystem.measure;

import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureDecision;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.scoring.FactorContribution;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskAssessment;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Rein rechnende Auswahl der Maßnahmenvorschläge (ohne Oberfläche und Datenbank, daher unit-testbar).
 * <p>
 * Umsetzung FA-16 (Vorschläge, keine automatischen Maßnahmen) und FA-10 (Bezug auf die Haupttreiber der
 * Erklärung):
 * <ul>
 *     <li>Bei Grün gibt es keine Vorschläge.</li>
 *     <li>Ab Gelb: die {@value #MAX_DRIVERS} stärksten risikoerhöhenden Treiber der Erklärung
 *     ({@link RiskAssessment#strongestDrivers}); nicht bewertbare und ausgeschaltete Indikatoren werden
 *     übersprungen.</li>
 *     <li>Je Treiber die Katalogeinträge des Indikators, deren Mindeststufe die Warnstufe erreicht, in der
 *     Reihenfolge des Katalogs.</li>
 * </ul>
 */
public final class MeasureSuggester {

    /** Anzahl der Treiber, zu denen Maßnahmen vorgeschlagen werden (wie in der KI-Prognose). */
    public static final int MAX_DRIVERS = 2;

    /**
     * Ein Vorschlag mit dem Treiber, aus dem er folgt, und der Entscheidung dieser Woche.
     *
     * @param driverLabel  fachliche Risikobezeichnung des Treibers, z. B. „Kostenüberschreitung“
     * @param driverPoints Risikopunkte des Treibers
     * @param decision     Entscheidung dieser Woche oder {@code null} (offen)
     */
    public record Suggestion(MeasureCatalogEntry entry, String driverLabel, double driverPoints,
                             MeasureDecision decision) {

        public boolean decided() {
            return decision != null;
        }
    }

    /**
     * Vorschläge einer Woche.
     *
     * @param level          Warnstufe der Bewertung
     * @param suggestions    Vorschläge, gruppiert nach Treiber (stärkster zuerst)
     * @param otherDecisions Entscheidungen dieser Woche zu Maßnahmen, die aktuell nicht (mehr) vorgeschlagen werden,
     *                       z. B. nach einer Konfigurationsänderung
     */
    public record Overview(WarningLevel level, List<Suggestion> suggestions, List<MeasureDecision> otherDecisions) {

        /** {@code true} bei Grün: Es werden keine Maßnahmen vorgeschlagen. */
        public boolean green() {
            return level == WarningLevel.GREEN;
        }
    }

    private MeasureSuggester() {
    }

    /**
     * @param level     gespeicherte Warnstufe der Woche
     * @param decisions Entscheidungen des Projekts in dieser Woche
     */
    public static Overview suggest(RiskAssessment risk, WarningLevel level, List<MeasureCatalogEntry> catalog,
                                   Collection<MeasureDecision> decisions) {
        Map<String, MeasureDecision> byCode = decisions.stream()
                .collect(Collectors.toMap(MeasureDecision::getMeasureCode, Function.identity(), (a, b) -> a));
        List<Suggestion> suggestions = new ArrayList<>();
        if (level != WarningLevel.GREEN) {
            for (FactorContribution driver : risk.strongestDrivers(MAX_DRIVERS)) {
                IndicatorCode code = driver.code();
                catalog.stream()
                        .filter(entry -> entry.indicator() == code && entry.appliesAt(level))
                        .forEach(entry -> suggestions.add(new Suggestion(entry, code.getRiskLabel(),
                                driver.riskPoints(), byCode.get(entry.code()))));
            }
        }
        Set<String> suggested = suggestions.stream().map(s -> s.entry().code()).collect(Collectors.toSet());
        List<MeasureDecision> others = decisions.stream()
                .filter(decision -> !suggested.contains(decision.getMeasureCode()))
                .toList();
        return new Overview(level, suggestions, others);
    }
}
