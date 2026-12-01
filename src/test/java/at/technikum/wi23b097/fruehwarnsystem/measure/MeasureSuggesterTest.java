package at.technikum.wi23b097.fruehwarnsystem.measure;

import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.IndicatorParameter;
import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureDecision;
import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureStrategy;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorStatus;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;
import at.technikum.wi23b097.fruehwarnsystem.measure.MeasureSuggester.Overview;
import at.technikum.wi23b097.fruehwarnsystem.measure.MeasureSuggester.Suggestion;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskAssessment;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Auswahl der Maßnahmenvorschläge aus Haupttreibern, Warnstufe und Katalog (FA-16, FA-10). */
class MeasureSuggesterTest {

    private static final List<MeasureCatalogEntry> CATALOG =
            new MeasureCatalog(new ClassPathResource("massnahmenkatalog.json")).entries();

    /** Modell mit Gewicht 1 für alle Indikatoren, Mittelwert 0, Standardabweichung 1. */
    private static ModelVersion model() {
        ModelVersion model = new ModelVersion(Instant.EPOCH, "test", 42, 0.1, 10, 0.1, 4, 0.3);
        List<IndicatorParameter> parameters = new ArrayList<>();
        for (IndicatorCode code : IndicatorCode.values()) {
            parameters.add(new IndicatorParameter(code, 1.0, 0.0, 1.0, 0));
        }
        model.setModel(-1.0, parameters, 1, 1);
        return model;
    }

    /**
     * Risikoorientiert: BURN 0,6 > CPI 1 − 0,7 = 0,3 > DEFECT_NET 0,2 > SCOPE_CHANGE 0,1; übrige neutral.
     */
    private static Map<IndicatorCode, IndicatorValue> values() {
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
        for (IndicatorCode code : IndicatorCode.values()) {
            double raw = switch (code) {
                case SPI -> 1.0;
                case CPI -> 0.7;
                case BURN -> 0.6;
                case DEFECT_NET -> 0.2;
                case SCOPE_CHANGE -> 0.1;
                default -> 0.0;
            };
            values.put(code, new IndicatorValue(code, raw, IndicatorStatus.OK, List.of(), null));
        }
        return values;
    }

    private static RiskAssessment risk(Map<IndicatorCode, IndicatorValue> values, Map<IndicatorCode, Double> factors) {
        return RiskScorer.assess(model(), factors, new IndicatorSet("P1", 5, values));
    }

    private static List<String> codes(Overview overview) {
        return overview.suggestions().stream().map(suggestion -> suggestion.entry().code()).toList();
    }

    @Test
    void noSuggestionsWhenGreen() {
        Overview overview = MeasureSuggester.suggest(risk(values(), Map.of()), WarningLevel.GREEN, CATALOG, List.of());

        assertThat(overview.green()).isTrue();
        assertThat(overview.suggestions()).isEmpty();
    }

    @Test
    void yellowShowsOnlyYellowEntriesOfTheTwoStrongestDrivers() {
        Overview overview = MeasureSuggester.suggest(risk(values(), Map.of()), WarningLevel.YELLOW, CATALOG, List.of());

        assertThat(codes(overview)).containsExactly("M08", "M09", "M05", "M07");
        assertThat(overview.suggestions()).extracting(Suggestion::driverLabel).containsExactly(
                IndicatorCode.BURN.getRiskLabel(), IndicatorCode.BURN.getRiskLabel(),
                IndicatorCode.CPI.getRiskLabel(), IndicatorCode.CPI.getRiskLabel());
        assertThat(overview.suggestions()).allSatisfy(suggestion -> {
            assertThat(suggestion.driverPoints()).isPositive();
            assertThat(suggestion.decided()).isFalse();
        });
    }

    @Test
    void redAddsRedEntries() {
        Overview overview = MeasureSuggester.suggest(risk(values(), Map.of()), WarningLevel.RED, CATALOG, List.of());

        assertThat(codes(overview)).containsExactly("M08", "M09", "M10", "M05", "M06", "M07");
    }

    @Test
    void switchedOffAndNotAssessableIndicatorsAreSkipped() {
        Map<IndicatorCode, IndicatorValue> values = values();
        values.put(IndicatorCode.CPI, new IndicatorValue(IndicatorCode.CPI, null, IndicatorStatus.UNKNOWN, List.of(),
                null));

        // BURN per Konfiguration ausgeschaltet, CPI unbekannt → DEFECT_NET und SCOPE_CHANGE rücken nach
        Overview overview = MeasureSuggester.suggest(risk(values, Map.of(IndicatorCode.BURN, 0.0)),
                WarningLevel.YELLOW, CATALOG, List.of());

        assertThat(codes(overview)).containsExactly("M13", "M15", "M16");
    }

    @Test
    void suggestionsCarryTheirDecisionAndOtherDecisionsAreListedSeparately() {
        MeasureDecision adopted = new MeasureDecision("P1", 5, "M07", IndicatorCode.CPI, MeasureStrategy.ACCEPT,
                "Abweichung bewusst akzeptieren", MeasureDecision.Decision.ADOPTED, null, ActorRole.PMO,
                Instant.EPOCH);
        // Entscheidung zu einem Code aus dem früheren Katalog: bleibt mit gespeichertem Text sichtbar
        MeasureDecision old = new MeasureDecision("P1", 5, "SPI-1", IndicatorCode.SPI, MeasureStrategy.MITIGATE,
                "Kritischen Pfad prüfen", MeasureDecision.Decision.DISMISSED, "nicht mehr relevant", ActorRole.PMO,
                Instant.EPOCH);

        Overview overview = MeasureSuggester.suggest(risk(values(), Map.of()), WarningLevel.YELLOW, CATALOG,
                List.of(adopted, old));

        assertThat(overview.suggestions()).filteredOn(Suggestion::decided).extracting(Suggestion::decision)
                .containsExactly(adopted);
        assertThat(overview.otherDecisions()).containsExactly(old);
    }
}
