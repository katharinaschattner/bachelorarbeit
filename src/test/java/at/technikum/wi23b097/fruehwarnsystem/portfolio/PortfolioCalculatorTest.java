package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.IndicatorParameter;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.ReferenceLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacity;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorStatus;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;
import at.technikum.wi23b097.fruehwarnsystem.indicator.RoleLoadTable;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Logik der Portfolio-Übersicht: Zeilen, Haupttreiber, Gründe, offene Alerts, Rollenauslastung (FA-12, FA-14). */
class PortfolioCalculatorTest {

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

    private static final ConfigVersion CONFIG = new ConfigVersion(Instant.EPOCH, "test", 40, 70, 3, 10, Map.of());

    /** Risikoorientierte Werte: SPI 0,7 → 0,3; BURN 0,5 (größter); CPI 1,2 → −0,2 (senkt); übrige 0. */
    private static IndicatorSet set(String projectId, int week, IndicatorValue... overrides) {
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
        for (IndicatorCode code : IndicatorCode.values()) {
            double raw = switch (code) {
                case SPI -> 0.7;
                case CPI -> 1.2;
                case BURN -> 0.5;
                default -> 0.0;
            };
            values.put(code, new IndicatorValue(code, raw, IndicatorStatus.OK, List.of(), null));
        }
        for (IndicatorValue override : overrides) {
            values.put(override.code(), override);
        }
        return new IndicatorSet(projectId, week, values);
    }

    private static Project project(String id) {
        return new Project(id, "Projekt " + id, "Kunde A", LocalDate.of(2026, 1, 5), LocalDate.of(2026, 5, 29),
                100_000, null);
    }

    private static Assessment assessment(String projectId, int week, double score, WarningLevel level) {
        return new Assessment(projectId, week, 1L, 1L, score, 0, level, false, false, false, ReferenceLevel.GREEN,
                "test", Instant.EPOCH, Instant.EPOCH);
    }

    @Test
    void mainDriverIsTheLargestRiskIncreasingFactor() {
        assertThat(PortfolioCalculator.mainDriver(RiskScorer.assess(model(), set("P1", 5))))
                .hasValueSatisfying(factor -> assertThat(factor.code()).isEqualTo(IndicatorCode.BURN));
    }

    @Test
    void noMainDriverWhenNoFactorIncreasesTheRisk() {
        IndicatorSet calm = set("P1", 5,
                new IndicatorValue(IndicatorCode.SPI, 1.1, IndicatorStatus.OK, List.of(), null),
                new IndicatorValue(IndicatorCode.BURN, -0.1, IndicatorStatus.OK, List.of(), null));

        assertThat(PortfolioCalculator.mainDriver(RiskScorer.assess(model(), calm))).isEmpty();
    }

    @Test
    void reasonsNameNotAssessableAndUnknownIndicators() {
        IndicatorSet set = set("P1", 1,
                new IndicatorValue(IndicatorCode.SPI_TREND, null, IndicatorStatus.INSUFFICIENT_HISTORY,
                        List.of("Terminentwicklung braucht mindestens 2 Wochen Verlauf"), null),
                new IndicatorValue(IndicatorCode.CPI, null, IndicatorStatus.UNKNOWN,
                        List.of("bisherige Kosten in Woche 1 unbekannt"), null));
        var risk = RiskScorer.assess(model(), set);

        assertThat(PortfolioCalculator.uncertaintyReason(risk))
                .contains("Terminentwicklung (zu wenig Historie)").contains("Kostenleistung (unbekannt)");
        assertThat(PortfolioCalculator.dataQualityReason(risk))
                .contains("Kostenleistung: bisherige Kosten in Woche 1 unbekannt").doesNotContain("Terminentwicklung");
        assertThat(PortfolioCalculator.uncertaintyReason(RiskScorer.assess(model(), set("P1", 5)))).isNull();
    }

    @Test
    void rowsAreSortedByScoreAndCountOnlyOpenAlertsUpToTheWeek() {
        Alert open = new Alert("P2", 4, WarningLevel.RED, WarningLevel.YELLOW, 80, false, 1L, 1L, Instant.EPOCH);
        Alert later = new Alert("P2", 9, WarningLevel.RED, WarningLevel.GREEN, 80, false, 1L, 1L, Instant.EPOCH);
        Alert confirmed = new Alert("P2", 2, WarningLevel.YELLOW, null, 50, false, 1L, 1L, Instant.EPOCH);
        confirmed.decide(Alert.Status.CONFIRMED, "geprüft", ActorRole.PMO, Instant.EPOCH);

        List<ProjectRow> rows = PortfolioCalculator.rows(5, List.of(project("P1"), project("P2"), project("P3")),
                Map.of("P1", assessment("P1", 5, 30, WarningLevel.GREEN), "P2", assessment("P2", 5, 85, WarningLevel.RED)),
                Map.of("P1", set("P1", 5), "P2", set("P2", 5)), Map.of("P1", 1, "P2", 2, "P3", 1), model(), CONFIG,
                List.of(open, later, confirmed));

        assertThat(rows).extracting(ProjectRow::projectId).containsExactly("P2", "P1");
        assertThat(rows.get(0).openAlerts()).isEqualTo(1);
        assertThat(rows.get(0).projectWeek()).isEqualTo(4);
        assertThat(rows.get(0).plannedWeeks()).isEqualTo(21);
        assertThat(rows.get(0).mainDriver()).isEqualTo(IndicatorCode.BURN.getRiskLabel());
        assertThat(PortfolioCalculator.countByLevel(rows))
                .containsEntry(WarningLevel.RED, 1L).containsEntry(WarningLevel.YELLOW, 0L).containsEntry(WarningLevel.GREEN, 1L);
    }

    @Test
    void roleLoadsFlagOverloadAndListOnlyProjectsWithDemand() {
        WeeklySnapshot a = demand("P1", 80, 0);
        WeeklySnapshot b = demand("P2", 50, 10);
        List<RoleCapacity> capacities = new ArrayList<>();
        for (Role role : Role.values()) {
            capacities.add(new RoleCapacity(role, 3, 100.0, null, null, "test", Instant.EPOCH));
        }
        RoleLoadTable table = RoleLoadTable.build(List.of(a, b), capacities);

        List<RoleLoadRow> loads = PortfolioCalculator.roleLoads(3, table, List.of("P1", "P2"));

        RoleLoadRow development = loads.get(Role.DEVELOPMENT.ordinal());
        assertThat(development.load()).isEqualTo(1.3);
        assertThat(development.overloaded()).isTrue();
        assertThat(development.projectIds()).containsExactly("P1", "P2");
        RoleLoadRow test = loads.get(Role.TEST.ordinal());
        assertThat(test.overloaded()).isFalse();
        assertThat(test.projectIds()).containsExactly("P2");
    }

    private static WeeklySnapshot demand(String projectId, double development, double test) {
        WeeklySnapshot snapshot = new WeeklySnapshot(projectId, 3, "test", Instant.EPOCH);
        snapshot.setValue(SnapshotField.DEMAND_DEVELOPMENT, development);
        snapshot.setValue(SnapshotField.DEMAND_TEST, test);
        snapshot.setValue(SnapshotField.DEMAND_ARCHITECTURE, 0.0);
        snapshot.setValue(SnapshotField.DEMAND_OPERATIONS, 0.0);
        return snapshot;
    }
}
