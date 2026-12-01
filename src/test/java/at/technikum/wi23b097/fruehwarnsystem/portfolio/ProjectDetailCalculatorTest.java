package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.domain.DataQualityFlag;
import at.technikum.wi23b097.fruehwarnsystem.domain.IndicatorParameter;
import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;
import at.technikum.wi23b097.fruehwarnsystem.domain.ReferenceLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorStatus;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.FactorRow;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.HistoryPoint;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.IndicatorRow;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.RegisterComparison;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskAssessment;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Logik der Projektdetailansicht (FA-05, FA-08, FA-10, FA-17, FA-21, TA-03). */
class ProjectDetailCalculatorTest {

    private static ModelVersion model() {
        ModelVersion model = new ModelVersion(Instant.EPOCH, "test", 42, 0.1, 10, 0.1, 4, 0.3);
        List<IndicatorParameter> parameters = new ArrayList<>();
        for (IndicatorCode code : IndicatorCode.values()) {
            parameters.add(new IndicatorParameter(code, 1.0, 0.0, 1.0, 0));
        }
        model.setModel(-1.0, parameters, 1, 1);
        return model;
    }

    /** SPI 0,7 (erhöht), CPI 1,2 (senkt), BURN 0,5 (erhöht am stärksten), SPI_TREND zu wenig Historie. */
    private static RiskAssessment risk() {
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
        values.put(IndicatorCode.SPI_TREND, new IndicatorValue(IndicatorCode.SPI_TREND, null,
                IndicatorStatus.INSUFFICIENT_HISTORY, List.of("braucht 2 Wochen"), null));
        return RiskScorer.assess(model(), new IndicatorSet("P1", 1, values));
    }

    @Test
    void allFactorsAreSortedByContributionWithNotAssessableLast() {
        List<FactorRow> rows = ProjectDetailCalculator.factorRows(risk());

        assertThat(rows).hasSize(IndicatorCode.values().length);
        assertThat(rows.getFirst().code()).isEqualTo(IndicatorCode.BURN);
        assertThat(rows.getFirst().label()).isEqualTo(IndicatorCode.BURN.getRiskLabel());
        assertThat(rows.getLast().code()).isEqualTo(IndicatorCode.SPI_TREND);
        assertThat(rows.getLast().direction()).isEqualTo("nicht bewertbar");
        assertThat(rows.getLast().status()).isEqualTo("zu wenig Historie");
        FactorRow cpi = rows.stream().filter(row -> row.code() == IndicatorCode.CPI).findFirst().orElseThrow();
        assertThat(cpi.direction()).isEqualTo("senkt das Risiko");
        assertThat(cpi.label()).isEqualTo(IndicatorCode.CPI.getName());
        assertThat(cpi.points()).isNegative();
    }

    @Test
    void switchedOffAndReweightedIndicatorsAreMarkedInTheFactorList() {
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
        for (IndicatorCode code : IndicatorCode.values()) {
            values.put(code, new IndicatorValue(code, code == IndicatorCode.BURN ? 0.5 : 0.0, IndicatorStatus.OK,
                    List.of(), null));
        }
        RiskAssessment assessment = RiskScorer.assess(model(), Map.of(IndicatorCode.ROLE_LOAD, 0.0,
                IndicatorCode.BURN, 0.5), new IndicatorSet("P1", 3, values));

        List<FactorRow> rows = ProjectDetailCalculator.factorRows(assessment);

        FactorRow roleLoad = rows.stream().filter(r -> r.code() == IndicatorCode.ROLE_LOAD).findFirst().orElseThrow();
        assertThat(roleLoad.direction()).isEqualTo("per Konfiguration ausgeschaltet");
        FactorRow burn = rows.stream().filter(r -> r.code() == IndicatorCode.BURN).findFirst().orElseThrow();
        assertThat(burn.notes()).contains("auf 50 % reduziert");
    }

    @Test
    void standardViewShowsAtMostFiveFactors() {
        assertThat(ProjectDetailCalculator.topFactorRows(risk())).hasSizeLessThanOrEqualTo(5)
                .allSatisfy(row -> assertThat(row.assessable()).isTrue());
    }

    @Test
    void indicatorRowsShowValueStatusAndNotes() {
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
        for (IndicatorCode code : IndicatorCode.values()) {
            values.put(code, new IndicatorValue(code, 1.0, IndicatorStatus.OK, List.of(), null));
        }
        values.put(IndicatorCode.CPI, new IndicatorValue(IndicatorCode.CPI, null, IndicatorStatus.UNKNOWN,
                List.of("bisherige Kosten in Woche 4 unbekannt"), null));
        values.put(IndicatorCode.ROLE_LOAD, new IndicatorValue(IndicatorCode.ROLE_LOAD, 1.3, IndicatorStatus.REPLACED,
                List.of("Kapazität Test ersetzt"), "am stärksten ausgelastet: Test (130 %)"));

        List<IndicatorRow> rows = ProjectDetailCalculator.indicatorRows(new IndicatorSet("P1", 4, values));

        IndicatorRow cpi = rows.get(IndicatorCode.CPI.ordinal());
        assertThat(cpi.valueText()).isEqualTo("–");
        assertThat(cpi.status()).isEqualTo("unbekannt");
        assertThat(cpi.notes()).contains("unbekannt");
        IndicatorRow roleLoad = rows.get(IndicatorCode.ROLE_LOAD.ordinal());
        assertThat(roleLoad.valueText()).isEqualTo("130 % Auslastung");
        assertThat(roleLoad.status()).isEqualTo("beruht auf ersetzten Werten");
        assertThat(roleLoad.notes()).startsWith("am stärksten ausgelastet").contains("Kapazität Test ersetzt");
    }

    @Test
    void qualityFlagsListReplacedAndUnknownValuesOfTheWeek() {
        WeeklySnapshot snapshot = new WeeklySnapshot("P1", 4, "test", Instant.EPOCH);
        snapshot.addQualityFlag(new DataQualityFlag(SnapshotField.ACTUAL_COST, QualityIssueType.REPLACED,
                "Wert fehlt; letzter bekannter Wert aus Woche 3 übernommen"));

        assertThat(ProjectDetailCalculator.qualityFlags(snapshot)).containsExactly(
                "bisherige Kosten ersetzt: Wert fehlt; letzter bekannter Wert aus Woche 3 übernommen");
    }

    @Test
    void registerComparisonMarksDeviationOfTwoLevels() {
        RegisterComparison none = ProjectDetailCalculator.compare(null, WarningLevel.RED);
        assertThat(none.manual()).isNull();
        assertThat(none.deviates()).isFalse();
        assertThat(ManualRiskRating.labelOf(none.manual())).isEqualTo("nicht gepflegt");

        assertThat(ProjectDetailCalculator.compare(ManualRiskRating.LOW, WarningLevel.RED).deviates()).isTrue();
        assertThat(ProjectDetailCalculator.compare(ManualRiskRating.HIGH, WarningLevel.GREEN).deviates()).isTrue();
        RegisterComparison oneLevel = ProjectDetailCalculator.compare(ManualRiskRating.MEDIUM, WarningLevel.RED);
        assertThat(oneLevel.levelDistance()).isEqualTo(1);
        assertThat(oneLevel.deviates()).isFalse();
    }

    @Test
    void historyEndsAtTheChosenWeekAndMarksAlerts() {
        List<Assessment> assessments = List.of(assessment(1, 20, WarningLevel.GREEN, false),
                assessment(2, 45, WarningLevel.YELLOW, false), assessment(3, 75, WarningLevel.RED, true),
                assessment(4, 80, WarningLevel.RED, true));
        List<Alert> alerts = List.of(
                new Alert("P1", 2, WarningLevel.YELLOW, WarningLevel.GREEN, 45, false, 1L, 1L, Instant.EPOCH),
                new Alert("P1", 3, WarningLevel.RED, WarningLevel.YELLOW, 75, false, 1L, 1L, Instant.EPOCH));

        List<HistoryPoint> history = ProjectDetailCalculator.history(assessments, alerts,
                Map.of(1, ManualRiskRating.LOW, 3, ManualRiskRating.HIGH), 3);

        assertThat(history).extracting(HistoryPoint::week).containsExactly(1, 2, 3);
        assertThat(history).extracting(HistoryPoint::alertLevel).containsExactly(null, WarningLevel.YELLOW, WarningLevel.RED);
        assertThat(history.get(2).trend()).isTrue();
        assertThat(history).extracting(HistoryPoint::manualRating)
                .containsExactly(ManualRiskRating.LOW, null, ManualRiskRating.HIGH);
    }

    @Test
    void weekChoiceFallsBackToLastWeekBeforeProjectEnd() {
        List<Integer> weeks = List.of(3, 4, 5, 6);

        assertThat(ProjectDetailService.chooseWeek(weeks, null)).isEqualTo(6);
        assertThat(ProjectDetailService.chooseWeek(weeks, 5)).isEqualTo(5);
        assertThat(ProjectDetailService.chooseWeek(weeks, 20)).isEqualTo(6);
        assertThat(ProjectDetailService.chooseWeek(weeks, 1)).isEqualTo(3);
    }

    private static Assessment assessment(int week, double score, WarningLevel level, boolean trend) {
        return new Assessment("P1", week, 1L, 1L, score, 0, level, trend, false, false, ReferenceLevel.GREEN,
                "test", Instant.EPOCH, Instant.EPOCH);
    }
}
