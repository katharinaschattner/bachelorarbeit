package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacity;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests der Datenqualitätsprüfung für Rollenkapazitäten (TA-03, TA-10). */
class CapacityQualityCheckerTest {

    private final ImportReport report = new ImportReport("test", Instant.EPOCH);

    private List<RoleCapacity> check(String body) {
        List<CsvRow> rows = CsvTableReader.read(new StringReader("role;week;availableHours\n" + body),
                CapacityQualityChecker.FILE_NAME, CapacityQualityChecker.COLUMNS);
        return CapacityQualityChecker.check(rows, "test", Instant.EPOCH, report);
    }

    @Test
    void zeroOrMissingCapacityIsCarriedForwardAndFlagged() {
        List<RoleCapacity> capacities = check("""
                TEST;1;120
                TEST;2;0
                TEST;3;
                """);

        assertThat(capacities).extracting(RoleCapacity::getAvailableHours).containsExactly(120.0, 120.0, 120.0);
        assertThat(capacities).extracting(RoleCapacity::getQualityIssue)
                .containsExactly(null, QualityIssueType.REPLACED, QualityIssueType.REPLACED);
        assertThat(capacities.get(1).getQualityMessage()).contains("größer als 0");
    }

    @Test
    void capacityMissingTooLongIsUnknown() {
        List<RoleCapacity> capacities = check("""
                DEVELOPMENT;1;400
                DEVELOPMENT;5;400
                """);

        assertThat(capacities).hasSize(5);
        assertThat(capacities.get(3).getAvailableHours()).isNull();
        assertThat(capacities.get(3).getQualityIssue()).isEqualTo(QualityIssueType.UNKNOWN);
    }

    @Test
    void unknownRoleIsRejected() {
        List<RoleCapacity> capacities = check("""
                MAX_MUSTERMANN;1;40
                development;1;400
                """);

        assertThat(capacities).extracting(RoleCapacity::getRole).containsExactly(Role.DEVELOPMENT);
        assertThat(report.getErrorCount()).isEqualTo(1);
    }
}
