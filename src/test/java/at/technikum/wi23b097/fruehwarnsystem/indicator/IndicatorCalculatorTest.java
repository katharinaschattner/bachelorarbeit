package at.technikum.wi23b097.fruehwarnsystem.indicator;

import at.technikum.wi23b097.fruehwarnsystem.domain.DataQualityFlag;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacity;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Unit-Tests je Frühindikator (FA-02) inklusive Behandlung ersetzter und unbekannter Werte (TA-03, FA-21). */
class IndicatorCalculatorTest {

    private static final double BUDGET = 100_000;

    /** Wochenstand mit unauffälligen Standardwerten; Bedarf nur in der Entwicklung. */
    private static WeeklySnapshot snapshot(String projectId, int week) {
        WeeklySnapshot snapshot = new WeeklySnapshot(projectId, week, "test", Instant.EPOCH);
        snapshot.setValue(SnapshotField.PLANNED_PROGRESS, 0.1 * week);
        snapshot.setValue(SnapshotField.ACTUAL_PROGRESS, 0.1 * week);
        snapshot.setValue(SnapshotField.ACTUAL_COST, 10_000.0 * week);
        snapshot.setValue(SnapshotField.OPEN_DEFECTS, 10.0);
        snapshot.setValue(SnapshotField.NEW_DEFECTS, 2.0);
        snapshot.setValue(SnapshotField.CLOSED_DEFECTS, 2.0);
        snapshot.setValue(SnapshotField.CHANGE_REQUESTS, 0.0);
        snapshot.setValue(SnapshotField.DEMAND_DEVELOPMENT, 60.0);
        snapshot.setValue(SnapshotField.DEMAND_TEST, 0.0);
        snapshot.setValue(SnapshotField.DEMAND_ARCHITECTURE, 0.0);
        snapshot.setValue(SnapshotField.DEMAND_OPERATIONS, 0.0);
        return snapshot;
    }

    private static WeeklySnapshot snapshot(int week) {
        return snapshot("P1", week);
    }

    private static List<WeeklySnapshot> history(int weeks) {
        List<WeeklySnapshot> history = new ArrayList<>();
        for (int week = 1; week <= weeks; week++) {
            history.add(snapshot(week));
        }
        return history;
    }

    private static void markReplaced(WeeklySnapshot snapshot, SnapshotField field) {
        snapshot.addQualityFlag(new DataQualityFlag(field, QualityIssueType.REPLACED, "Test"));
    }

    private static void markUnknown(WeeklySnapshot snapshot, SnapshotField field) {
        snapshot.setValue(field, null);
        snapshot.addQualityFlag(new DataQualityFlag(field, QualityIssueType.UNKNOWN, "Test"));
    }

    @Nested
    class Spi {

        @Test
        void isActualDividedByPlannedProgressAndOrientedAsOneMinusSpi() {
            WeeklySnapshot snapshot = snapshot(4);
            snapshot.setValue(SnapshotField.ACTUAL_PROGRESS, 0.32);

            IndicatorValue spi = IndicatorCalculator.spi(snapshot);

            assertThat(spi.value()).isCloseTo(0.8, within(1e-12));
            assertThat(spi.riskValue()).isCloseTo(0.2, within(1e-12));
            assertThat(spi.status()).isEqualTo(IndicatorStatus.OK);
            assertThat(spi.notes()).isEmpty();
        }

        @Test
        void replacedInputIsNotedAtTheIndicator() {
            WeeklySnapshot snapshot = snapshot(4);
            markReplaced(snapshot, SnapshotField.ACTUAL_PROGRESS);

            IndicatorValue spi = IndicatorCalculator.spi(snapshot);

            assertThat(spi.status()).isEqualTo(IndicatorStatus.REPLACED);
            assertThat(spi.value()).isNotNull();
            assertThat(spi.notes()).singleElement().asString().contains("tatsächlicher Fertigstellungsgrad in Woche 4 ersetzt");
        }

        @Test
        void unknownInputMakesIndicatorUnknownNeverZero() {
            WeeklySnapshot snapshot = snapshot(4);
            markUnknown(snapshot, SnapshotField.PLANNED_PROGRESS);

            IndicatorValue spi = IndicatorCalculator.spi(snapshot);

            assertThat(spi.status()).isEqualTo(IndicatorStatus.UNKNOWN);
            assertThat(spi.value()).isNull();
            assertThat(spi.riskValue()).isNull();
        }

        @Test
        void plannedProgressZeroIsUndefined() {
            WeeklySnapshot snapshot = snapshot(4);
            snapshot.setValue(SnapshotField.PLANNED_PROGRESS, 0.0);

            assertThat(IndicatorCalculator.spi(snapshot).isUnknown()).isTrue();
        }
    }

    @Nested
    class SpiTrend {

        @Test
        void isSlopeOfSpiOverTheLastFourWeeks() {
            List<WeeklySnapshot> history = history(6);
            // SPI der Wochen 3–6: 1,0 · 0,95 · 0,90 · 0,85 → Steigung −0,05 je Woche; Wochen 1–2 zählen nicht
            history.get(0).setValue(SnapshotField.ACTUAL_PROGRESS, 0.0);
            history.get(1).setValue(SnapshotField.ACTUAL_PROGRESS, 0.4);
            for (int week = 3; week <= 6; week++) {
                double spi = 1.0 - 0.05 * (week - 3);
                history.get(week - 1).setValue(SnapshotField.ACTUAL_PROGRESS, spi * 0.1 * week);
            }

            IndicatorValue trend = IndicatorCalculator.spiTrend(history);

            assertThat(trend.value()).isCloseTo(-0.05, within(1e-12));
            assertThat(trend.riskValue()).isCloseTo(0.05, within(1e-12));
            assertThat(trend.notes()).isEmpty();
        }

        @Test
        void hasInsufficientHistoryInTheFirstWeekWhichIsNoDataGap() {
            IndicatorValue firstWeek = IndicatorCalculator.spiTrend(history(1));

            assertThat(firstWeek.status()).isEqualTo(IndicatorStatus.INSUFFICIENT_HISTORY);
            assertThat(firstWeek.value()).isNull();
            assertThat(firstWeek.isUnknown()).isFalse();
        }

        @Test
        void notesShortWindow() {

            IndicatorValue twoWeeks = IndicatorCalculator.spiTrend(history(2));
            assertThat(twoWeeks.value()).isCloseTo(0.0, within(1e-12));
            assertThat(twoWeeks.notes()).anySatisfy(note -> assertThat(note).contains("2 statt 4 Wochen"));
        }

        @Test
        void unknownValueWinsOverInsufficientHistory() {
            List<WeeklySnapshot> history = history(1);
            markUnknown(history.get(0), SnapshotField.ACTUAL_PROGRESS);

            assertThat(IndicatorCalculator.spiTrend(history).status()).isEqualTo(IndicatorStatus.UNKNOWN);
        }

        @Test
        void unknownSpiInsideWindowMakesTrendUnknown() {
            List<WeeklySnapshot> history = history(6);
            markUnknown(history.get(3), SnapshotField.ACTUAL_PROGRESS);

            assertThat(IndicatorCalculator.spiTrend(history).isUnknown()).isTrue();
        }

        @Test
        void unknownSpiOutsideWindowDoesNotMatter() {
            List<WeeklySnapshot> history = history(6);
            markUnknown(history.get(0), SnapshotField.ACTUAL_PROGRESS);

            assertThat(IndicatorCalculator.spiTrend(history).status()).isEqualTo(IndicatorStatus.OK);
        }
    }

    @Nested
    class Cpi {

        @Test
        void isEarnedValueDividedByActualCost() {
            WeeklySnapshot snapshot = snapshot(5);
            snapshot.setValue(SnapshotField.ACTUAL_PROGRESS, 0.5);
            snapshot.setValue(SnapshotField.ACTUAL_COST, 62_500.0);

            IndicatorValue cpi = IndicatorCalculator.cpi(snapshot, BUDGET);

            assertThat(cpi.value()).isCloseTo(0.8, within(1e-12));
            assertThat(cpi.riskValue()).isCloseTo(0.2, within(1e-12));
        }

        @Test
        void zeroCostIsUndefinedAndUnknownCostIsUnknown() {
            WeeklySnapshot zero = snapshot(5);
            zero.setValue(SnapshotField.ACTUAL_COST, 0.0);
            WeeklySnapshot unknown = snapshot(5);
            markUnknown(unknown, SnapshotField.ACTUAL_COST);

            assertThat(IndicatorCalculator.cpi(zero, BUDGET).isUnknown()).isTrue();
            assertThat(IndicatorCalculator.cpi(unknown, BUDGET).isUnknown()).isTrue();
        }

        @Test
        void replacedCostIsNoted() {
            WeeklySnapshot snapshot = snapshot(5);
            markReplaced(snapshot, SnapshotField.ACTUAL_COST);

            assertThat(IndicatorCalculator.cpi(snapshot, BUDGET).status()).isEqualTo(IndicatorStatus.REPLACED);
        }
    }

    @Nested
    class Burn {

        @Test
        void isBudgetShareSpentMinusProgress() {
            WeeklySnapshot snapshot = snapshot(5);
            snapshot.setValue(SnapshotField.ACTUAL_PROGRESS, 0.5);
            snapshot.setValue(SnapshotField.ACTUAL_COST, 60_000.0);

            IndicatorValue burn = IndicatorCalculator.burn(snapshot, BUDGET);

            assertThat(burn.value()).isCloseTo(0.1, within(1e-12));
            assertThat(burn.riskValue()).isEqualTo(burn.value());
        }

        @Test
        void unknownProgressMakesBurnUnknown() {
            WeeklySnapshot snapshot = snapshot(5);
            markUnknown(snapshot, SnapshotField.ACTUAL_PROGRESS);

            assertThat(IndicatorCalculator.burn(snapshot, BUDGET).isUnknown()).isTrue();
        }
    }

    @Nested
    class DefectBacklog {

        @Test
        void isOpenDefectsRelativeToMeanOfFirstFourWeeks() {
            List<WeeklySnapshot> history = history(6);
            history.get(0).setValue(SnapshotField.OPEN_DEFECTS, 8.0);
            history.get(1).setValue(SnapshotField.OPEN_DEFECTS, 12.0);
            history.get(4).setValue(SnapshotField.OPEN_DEFECTS, 99.0);
            history.get(5).setValue(SnapshotField.OPEN_DEFECTS, 25.0);

            IndicatorValue backlog = IndicatorCalculator.defectBacklog(history);

            assertThat(backlog.value()).isCloseTo(2.5, within(1e-12));
            assertThat(backlog.notes()).isEmpty();
        }

        @Test
        void baselineBelowOneIsRaisedToOne() {
            List<WeeklySnapshot> history = history(5);
            history.forEach(snapshot -> snapshot.setValue(SnapshotField.OPEN_DEFECTS, 0.0));
            history.get(4).setValue(SnapshotField.OPEN_DEFECTS, 3.0);

            assertThat(IndicatorCalculator.defectBacklog(history).value()).isCloseTo(3.0, within(1e-12));
        }

        @Test
        void earlyWeeksUseAvailableWeeksOnlyAndSayHowMany() {
            IndicatorValue backlog = IndicatorCalculator.defectBacklog(history(2));

            assertThat(backlog.value()).isCloseTo(1.0, within(1e-12));
            assertThat(backlog.notes()).anySatisfy(note -> assertThat(note).contains("2 statt 4 Wochen"));
        }

        @Test
        void unknownBaselineWeekIsSkippedAndNoted() {
            List<WeeklySnapshot> history = history(6);
            markUnknown(history.get(0), SnapshotField.OPEN_DEFECTS);
            history.get(1).setValue(SnapshotField.OPEN_DEFECTS, 4.0);
            history.get(5).setValue(SnapshotField.OPEN_DEFECTS, 16.0);

            IndicatorValue backlog = IndicatorCalculator.defectBacklog(history);

            // Basis aus den Wochen 2–4: (4 + 10 + 10) / 3 = 8
            assertThat(backlog.value()).isCloseTo(2.0, within(1e-12));
            assertThat(backlog.status()).isEqualTo(IndicatorStatus.REPLACED);
            assertThat(backlog.notes()).anySatisfy(note -> assertThat(note).contains("ohne Woche 1"));
        }

        @Test
        void unknownCurrentValueOrWholeBaselineMakesIndicatorUnknown() {
            List<WeeklySnapshot> current = history(6);
            markUnknown(current.get(5), SnapshotField.OPEN_DEFECTS);
            List<WeeklySnapshot> baseline = history(6);
            baseline.subList(0, 4).forEach(snapshot -> markUnknown(snapshot, SnapshotField.OPEN_DEFECTS));

            assertThat(IndicatorCalculator.defectBacklog(current).isUnknown()).isTrue();
            assertThat(IndicatorCalculator.defectBacklog(baseline).isUnknown()).isTrue();
        }
    }

    @Nested
    class DefectNet {

        @Test
        void isMeanNetInflowOfTheLastThreeWeeks() {
            List<WeeklySnapshot> history = history(5);
            history.get(1).setValue(SnapshotField.NEW_DEFECTS, 50.0);
            history.get(2).setValue(SnapshotField.NEW_DEFECTS, 5.0);
            history.get(3).setValue(SnapshotField.NEW_DEFECTS, 5.0);
            history.get(3).setValue(SnapshotField.CLOSED_DEFECTS, 2.0);
            history.get(4).setValue(SnapshotField.NEW_DEFECTS, 3.0);
            history.get(4).setValue(SnapshotField.CLOSED_DEFECTS, 3.0);

            // (5 − 2) + (5 − 2) + (3 − 3) = 6 → Mittelwert 2; Woche 2 liegt außerhalb des Fensters
            assertThat(IndicatorCalculator.defectNet(history).value()).isCloseTo(2.0, within(1e-12));
        }

        @Test
        void unknownCountInWindowMakesIndicatorUnknown() {
            List<WeeklySnapshot> history = history(5);
            markUnknown(history.get(4), SnapshotField.CLOSED_DEFECTS);

            assertThat(IndicatorCalculator.defectNet(history).isUnknown()).isTrue();
        }
    }

    @Nested
    class ScopeChange {

        @Test
        void isSumOfChangeRequestsOfTheLastFourWeeks() {
            List<WeeklySnapshot> history = history(6);
            history.get(0).setValue(SnapshotField.CHANGE_REQUESTS, 9.0);
            history.get(2).setValue(SnapshotField.CHANGE_REQUESTS, 1.0);
            history.get(5).setValue(SnapshotField.CHANGE_REQUESTS, 3.0);

            assertThat(IndicatorCalculator.scopeChange(history).value()).isCloseTo(4.0, within(1e-12));
        }

        @Test
        void replacedValueInWindowIsNoted() {
            List<WeeklySnapshot> history = history(6);
            markReplaced(history.get(4), SnapshotField.CHANGE_REQUESTS);

            IndicatorValue scope = IndicatorCalculator.scopeChange(history);

            assertThat(scope.status()).isEqualTo(IndicatorStatus.REPLACED);
            assertThat(scope.notes()).anySatisfy(note -> assertThat(note).contains("Woche 5"));
        }
    }

    @Nested
    class RoleLoad {

        private RoleCapacity capacity(Role role, double hours, QualityIssueType issue) {
            return new RoleCapacity(role, 1, hours, issue, null, "test", Instant.EPOCH);
        }

        private List<RoleCapacity> capacities() {
            return List.of(capacity(Role.DEVELOPMENT, 100, null), capacity(Role.TEST, 10, null),
                    capacity(Role.ARCHITECTURE, 100, null), capacity(Role.OPERATIONS, 100, null));
        }

        @Test
        void isHighestLoadOverTheRolesTheProjectNeeds() {
            WeeklySnapshot own = snapshot("P1", 1);
            WeeklySnapshot other = snapshot("P2", 1);
            other.setValue(SnapshotField.DEMAND_TEST, 30.0);
            RoleLoadTable table = RoleLoadTable.build(List.of(own, other), capacities());

            IndicatorValue ownLoad = IndicatorCalculator.roleLoad(own, table);
            IndicatorValue otherLoad = IndicatorCalculator.roleLoad(other, table);

            // Entwicklung: (60 + 60) / 100 = 1,2; Test ist überlastet (3,0), betrifft aber nur P2
            assertThat(ownLoad.value()).isCloseTo(1.2, within(1e-12));
            assertThat(ownLoad.detail()).contains("Entwicklung").contains("120 %");
            assertThat(otherLoad.value()).isCloseTo(3.0, within(1e-12));
            assertThat(otherLoad.detail()).contains("Test");
        }

        @Test
        void missingDemandOfAnotherProjectIsCarriedForwardAndMarkedReplaced() {
            List<RoleCapacity> twoWeeks = new ArrayList<>(capacities());
            twoWeeks.add(new RoleCapacity(Role.DEVELOPMENT, 2, 100.0, null, null, "test", Instant.EPOCH));
            WeeklySnapshot own = snapshot("P1", 2);
            WeeklySnapshot otherWeek1 = snapshot("P2", 1);
            otherWeek1.setValue(SnapshotField.DEMAND_DEVELOPMENT, 30.0);
            WeeklySnapshot otherWeek2 = snapshot("P2", 2);
            markUnknown(otherWeek2, SnapshotField.DEMAND_DEVELOPMENT);
            RoleLoadTable table = RoleLoadTable.build(List.of(own, otherWeek1, otherWeek2), twoWeeks);

            IndicatorValue load = IndicatorCalculator.roleLoad(own, table);

            // (60 + 30 aus Woche 1) / 100
            assertThat(load.value()).isCloseTo(0.9, within(1e-12));
            assertThat(load.status()).isEqualTo(IndicatorStatus.REPLACED);
            assertThat(load.notes()).anySatisfy(note -> assertThat(note)
                    .contains("ersetzt (letzter bekannter Wert fortgeschrieben) bei 1 Projekt: P2"));
        }

        @Test
        void projectWithoutAnyKnownDemandIsLeftOutAndLoadIsLowerBound() {
            WeeklySnapshot own = snapshot("P1", 1);
            WeeklySnapshot other = snapshot("P2", 1);
            markUnknown(other, SnapshotField.DEMAND_DEVELOPMENT);
            RoleLoadTable table = RoleLoadTable.build(List.of(own, other), capacities());

            IndicatorValue load = IndicatorCalculator.roleLoad(own, table);

            // nur der eigene Bedarf: 60 / 100
            assertThat(load.value()).isCloseTo(0.6, within(1e-12));
            assertThat(load.status()).isEqualTo(IndicatorStatus.REPLACED);
            assertThat(load.notes()).anySatisfy(note -> assertThat(note).contains("noch ohne Wert bei 1 Projekt: P2")
                    .contains("Untergrenze"));
        }

        @Test
        void replacedCapacityIsNoted() {
            WeeklySnapshot own = snapshot("P1", 1);
            List<RoleCapacity> capacities = List.of(capacity(Role.DEVELOPMENT, 100, QualityIssueType.REPLACED),
                    capacity(Role.TEST, 10, null), capacity(Role.ARCHITECTURE, 100, null),
                    capacity(Role.OPERATIONS, 100, null));

            IndicatorValue load = IndicatorCalculator.roleLoad(own, RoleLoadTable.build(List.of(own), capacities));

            assertThat(load.status()).isEqualTo(IndicatorStatus.REPLACED);
            assertThat(load.value()).isCloseTo(0.6, within(1e-12));
        }

        @Test
        void missingCapacityMakesLoadUnknown() {
            WeeklySnapshot own = snapshot("P1", 1);

            IndicatorValue load = IndicatorCalculator.roleLoad(own, RoleLoadTable.build(List.of(own), List.of()));

            assertThat(load.isUnknown()).isTrue();
        }

        @Test
        void projectWithoutRoleDemandHasZeroLoadWithNote() {
            WeeklySnapshot own = snapshot("P1", 1);
            own.setValue(SnapshotField.DEMAND_DEVELOPMENT, 0.0);

            IndicatorValue load = IndicatorCalculator.roleLoad(own, RoleLoadTable.build(List.of(own), capacities()));

            assertThat(load.value()).isZero();
            assertThat(load.notes()).singleElement().asString().contains("keine Rolle");
        }
    }

    @Nested
    class WholeProject {

        private final Project project = new Project("P1", "Test", "Kunde A", LocalDate.of(2026, 1, 5),
                LocalDate.of(2026, 6, 26), BUDGET, null);

        @Test
        void calculatesAllEightIndicatorsForEveryWeekWithoutLookingAhead() {
            List<WeeklySnapshot> history = history(5);
            history.get(4).setValue(SnapshotField.ACTUAL_PROGRESS, 0.1);
            List<RoleCapacity> capacities = new ArrayList<>();
            for (int week = 1; week <= 5; week++) {
                for (Role role : Role.values()) {
                    capacities.add(new RoleCapacity(role, week, 100.0, null, null, "test", Instant.EPOCH));
                }
            }
            RoleLoadTable table = RoleLoadTable.build(history, capacities);

            List<IndicatorSet> sets = IndicatorCalculator.calculateAll(project, history, table);

            assertThat(sets).hasSize(5).extracting(IndicatorSet::week).containsExactly(1, 2, 3, 4, 5);
            assertThat(sets.get(3).values()).hasSize(IndicatorCode.values().length);
            assertThat(sets.get(3).get(IndicatorCode.SPI).value()).isCloseTo(1.0, within(1e-12));
            assertThat(sets.get(4).get(IndicatorCode.SPI).value()).isCloseTo(0.2, within(1e-12));
            assertThat(sets.get(0).get(IndicatorCode.SPI_TREND).status())
                    .isEqualTo(IndicatorStatus.INSUFFICIENT_HISTORY);
            assertThat(sets.get(0).hasUnknown()).isFalse();
            assertThat(sets.get(0).hasInsufficientHistory()).isTrue();
        }

        @Test
        void sameInputGivesSameResult() {
            List<WeeklySnapshot> history = history(8);
            RoleLoadTable table = RoleLoadTable.build(history, List.of());

            assertThat(IndicatorCalculator.calculateAll(project, history, table))
                    .isEqualTo(IndicatorCalculator.calculateAll(project, history, table));
        }
    }
}
