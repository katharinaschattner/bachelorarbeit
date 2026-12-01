package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests der Datenqualitätsprüfung für Wochenstände (TA-03, FA-21). */
class SnapshotQualityCheckerTest {

    private static final String HEADER = String.join(";", SnapshotQualityChecker.REQUIRED_COLUMNS) + "\n";
    private static final Instant IMPORTED_AT = Instant.parse("2026-10-26T12:00:00Z");

    private final ImportReport report = new ImportReport("test", IMPORTED_AT);

    private List<WeeklySnapshot> check(String body) {
        return check(HEADER, body);
    }

    private List<WeeklySnapshot> check(String header, String body) {
        List<CsvRow> rows = CsvTableReader.read(new StringReader(header + body), SnapshotQualityChecker.FILE_NAME,
                SnapshotQualityChecker.REQUIRED_COLUMNS);
        return SnapshotQualityChecker.check(rows, Set.of("P1", "P2"), "test", IMPORTED_AT, report);
    }

    @Test
    void completeRowsAreImportedWithoutFlagsAndWithSourceAndTimestamp() {
        List<WeeklySnapshot> snapshots = check("""
                P1;1;0.1;0.1;1000;2;2;0;0;100;20;0;0
                P1;2;0.2;0.2;2000;3;2;1;1;100;20;0;0
                """);

        assertThat(snapshots).hasSize(2);
        WeeklySnapshot second = snapshots.get(1);
        assertThat(second.getActualCost()).isEqualTo(2000.0);
        assertThat(second.getOpenDefects()).isEqualTo(3);
        assertThat(second.getRoleDemand()).containsEntry(Role.DEVELOPMENT, 100.0).containsEntry(Role.TEST, 20.0)
                .containsEntry(Role.ARCHITECTURE, 0.0);
        assertThat(second.getQualityFlags()).isEmpty();
        assertThat(second.getDataSource()).isEqualTo("test");
        assertThat(second.getImportedAt()).isEqualTo(IMPORTED_AT);
        assertThat(report.getIssues()).isEmpty();
    }

    @Test
    void registerEntryIsReadPerWeekAndMissingMeansNotMaintained() {
        String header = String.join(";", SnapshotQualityChecker.COLUMNS) + "\n";
        List<WeeklySnapshot> snapshots = check(header, """
                P1;1;0.1;0.1;1000;2;2;0;0;100;20;0;0;LOW
                P1;2;0.2;0.2;2000;3;2;1;1;100;20;0;0;
                P1;3;0.3;0.3;3000;3;2;1;1;100;20;0;0;high
                P1;4;0.4;0.4;4000;3;2;1;1;100;20;0;0;sehr hoch
                """);

        assertThat(snapshots).extracting(WeeklySnapshot::getManualRiskRating)
                .containsExactly(ManualRiskRating.LOW, null, ManualRiskRating.HIGH, null);
        assertThat(snapshots.get(1).getQualityFlags()).isEmpty();
        assertThat(report.getIssues()).singleElement()
                .satisfies(issue -> assertThat(issue.message()).contains("als nicht gepflegt behandelt"));
    }

    @Test
    void filesWithoutRegisterColumnCanStillBeImported() {
        assertThat(check("P1;1;0.1;0.1;1000;2;2;0;0;100;20;0;0\n"))
                .singleElement().satisfies(snapshot -> assertThat(snapshot.getManualRiskRating()).isNull());
    }

    @Test
    void emptyCellIsCarriedForwardAndFlaggedAsReplaced() {
        List<WeeklySnapshot> snapshots = check("""
                P1;1;0.1;0.1;1000;2;2;0;0;100;20;0;0
                P1;2;0.2;;2000;3;2;1;1;100;;0;0
                """);

        WeeklySnapshot second = snapshots.get(1);
        assertThat(second.getActualProgress()).isEqualTo(0.1);
        assertThat(second.hasFlag(SnapshotField.ACTUAL_PROGRESS, QualityIssueType.REPLACED)).isTrue();
        assertThat(second.getRoleDemand()).containsEntry(Role.TEST, 20.0);
        assertThat(second.hasFlag(SnapshotField.DEMAND_TEST, QualityIssueType.REPLACED)).isTrue();
        assertThat(second.hasUnknownValues()).isFalse();
        assertThat(report.getValueIssueCount(QualityIssueType.REPLACED)).isEqualTo(2);
    }

    @Test
    void valueMissingForThreeWeeksBecomesUnknownAndSnapshotIsMarked() {
        List<WeeklySnapshot> snapshots = check("""
                P1;1;0.1;0.1;1000;2;2;0;0;100;20;0;0
                P1;2;0.2;0.2;2000;;2;1;1;100;20;0;0
                P1;3;0.3;0.3;3000;;2;1;1;100;20;0;0
                P1;4;0.4;0.4;4000;;2;1;1;100;20;0;0
                """);

        WeeklySnapshot fourth = snapshots.get(3);
        assertThat(fourth.getOpenDefects()).isNull();
        assertThat(fourth.hasFlag(SnapshotField.OPEN_DEFECTS, QualityIssueType.UNKNOWN)).isTrue();
        assertThat(fourth.hasUnknownValues()).isTrue();
        assertThat(snapshots.get(2).getOpenDefects()).isEqualTo(2);
    }

    @Test
    void missingWeekRowIsFilledAndAllValuesAreFlagged() {
        List<WeeklySnapshot> snapshots = check("""
                P1;1;0.1;0.1;1000;2;2;0;0;100;20;0;0
                P1;3;0.3;0.3;3000;4;2;1;1;100;20;0;0
                """);

        assertThat(snapshots).extracting(WeeklySnapshot::getWeek).containsExactly(1, 2, 3);
        WeeklySnapshot filled = snapshots.get(1);
        assertThat(filled.getActualCost()).isEqualTo(1000.0);
        assertThat(filled.getQualityFlags()).hasSize(SnapshotField.values().length)
                .allSatisfy(flag -> assertThat(flag.getMessage()).contains("Wochenzeile fehlt"));
        assertThat(report.getIssues()).anySatisfy(issue -> assertThat(issue.message()).contains("Wochenzeile 2"));
    }

    @Test
    void invalidValuesAreTreatedAsMissingNotAsValid() {
        List<WeeklySnapshot> snapshots = check("""
                P1;1;0.1;0.1;1000;2;2;0;0;100;20;0;0
                P1;2;0.2;1.7;-50;abc;2;1;1;100;20;0;0
                """);

        WeeklySnapshot second = snapshots.get(1);
        assertThat(second.getActualProgress()).isEqualTo(0.1);
        assertThat(second.getActualCost()).isEqualTo(1000.0);
        assertThat(second.getOpenDefects()).isEqualTo(2);
        assertThat(second.getQualityFlags()).extracting(flag -> flag.getMessage())
                .anySatisfy(message -> assertThat(message).contains("„-50“"))
                .anySatisfy(message -> assertThat(message).contains("„abc“"));
    }

    @Test
    void decreasingCumulativeValueIsRejectedAsImplausibleAndReplacedWithReasonAndOriginalValue() {
        List<WeeklySnapshot> snapshots = check("""
                P1;1;0.1;0.1;5000;2;2;0;0;100;20;0;0
                P1;2;0.2;0.2;500;2;2;0;0;100;20;0;0
                P1;3;0.3;0.3;7000;2;2;0;0;100;20;0;0
                """);

        WeeklySnapshot second = snapshots.get(1);
        assertThat(second.getActualCost()).isEqualTo(5000.0);
        assertThat(second.hasFlag(SnapshotField.ACTUAL_COST, QualityIssueType.REPLACED)).isTrue();
        assertThat(second.getQualityFlags()).singleElement().satisfies(flag -> assertThat(flag.getMessage())
                .contains("unplausibler Wert „500“").contains("„5000“ in Woche 1").contains("aus Woche 1 übernommen"));
        assertThat(snapshots.get(2).getActualCost()).isEqualTo(7000.0);
        assertThat(snapshots.get(2).getQualityFlags()).isEmpty();
        assertThat(report.getImplausibleCount()).isEqualTo(1);
        assertThat(report.getValueIssueCount(QualityIssueType.REPLACED)).isEqualTo(1);
    }

    @Test
    void permanentCorrectionDownwardsIsOnlyRejectedInItsFirstWeek() {
        List<WeeklySnapshot> snapshots = check("""
                P1;1;0.1;0.1;5000;2;2;0;0;100;20;0;0
                P1;2;0.2;0.2;4000;2;2;0;0;100;20;0;0
                P1;3;0.3;0.3;4500;2;2;0;0;100;20;0;0
                P1;4;0.4;0.4;5500;2;2;0;0;100;20;0;0
                """);

        assertThat(snapshots).extracting(WeeklySnapshot::getActualCost).containsExactly(5000.0, 5000.0, 4500.0, 5500.0);
        assertThat(report.getImplausibleCount()).isEqualTo(1);
    }

    @Test
    void rowsWithUnknownProjectInvalidWeekOrDuplicateWeekAreRejected() {
        List<WeeklySnapshot> snapshots = check("""
                P1;1;0.1;0.1;1000;2;2;0;0;100;20;0;0
                P1;1;0.9;0.9;9000;2;2;0;0;100;20;0;0
                PX;1;0.1;0.1;1000;2;2;0;0;100;20;0;0
                P2;0;0.1;0.1;1000;2;2;0;0;100;20;0;0
                """);

        assertThat(snapshots).hasSize(1);
        assertThat(snapshots.get(0).getActualCost()).isEqualTo(1000.0);
        assertThat(report.getErrorCount()).isEqualTo(3);
        assertThat(report.getIssues()).extracting(ImportIssue::line).containsExactly(3, 4, 5);
    }
}
