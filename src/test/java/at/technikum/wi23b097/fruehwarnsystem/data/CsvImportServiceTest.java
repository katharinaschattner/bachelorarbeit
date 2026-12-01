package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacityRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.io.StringReader;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Integrationstest des CSV-Imports mit Persistenz in H2 (TA-01, TA-02, TA-03, FA-21). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:importtest")
class CsvImportServiceTest {

    private static final Path VALID_DIR = Path.of("src/test/resources/csv/valid");
    private static final Instant NOW = Instant.parse("2026-10-26T12:00:00Z");

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private CsvImportService importService;
    @Autowired
    private ProjectRepository projectRepository;
    @Autowired
    private WeeklySnapshotRepository snapshotRepository;
    @Autowired
    private RoleCapacityRepository capacityRepository;

    @BeforeEach
    void importSampleData() {
        importService.importDirectory(VALID_DIR);
    }

    @Test
    void importPersistsProjectsSnapshotsAndCapacities() {
        assertThat(projectRepository.count()).isEqualTo(2);
        // P001: Wochen 1–4, P002: Wochen 1–3 (Woche 2 aufgefüllt)
        assertThat(snapshotRepository.count()).isEqualTo(7);
        assertThat(capacityRepository.findByRoleOrderByWeek(Role.TEST)).hasSize(4);
    }

    @Test
    void dataSourceTimestampAndQualityFlagsAreStoredPerSnapshot() {
        List<WeeklySnapshot> p001 = snapshotRepository.findByProjectIdOrderByWeek("P001");
        WeeklySnapshot week3 = p001.get(2);

        assertThat(week3.getDataSource()).isEqualTo(VALID_DIR.toString());
        assertThat(week3.getImportedAt()).isEqualTo(NOW);
        assertThat(week3.getActualProgress()).isEqualTo(0.09);
        assertThat(week3.hasFlag(SnapshotField.ACTUAL_PROGRESS, QualityIssueType.REPLACED)).isTrue();

        WeeklySnapshot p002Week2 = snapshotRepository.findByProjectIdOrderByWeek("P002").get(1);
        assertThat(p002Week2.getWeek()).isEqualTo(2);
        assertThat(p002Week2.getQualityFlags()).isNotEmpty();
    }

    @Test
    void reportSummarisesTheImport() {
        ImportReport report = importService.importDirectory(VALID_DIR);

        assertThat(report.getProjectCount()).isEqualTo(2);
        assertThat(report.getSnapshotCount()).isEqualTo(7);
        assertThat(report.getCapacityCount()).isEqualTo(16);
        // 1 leere Zelle (P001) + 11 Werte der fehlenden Wochenzeile (P002)
        assertThat(report.getValueIssueCount(QualityIssueType.REPLACED)).isEqualTo(12);
        assertThat(report.getErrorCount()).isZero();
        assertThat(report.summary()).contains("2 Projekte");
    }

    @Test
    void newImportReplacesPreviousData() {
        importService.importCsv(
                new StringReader(String.join(";", ProjectCsvMapper.COLUMNS) + "\n"
                        + "P9;Neu;X;2026-01-05;2026-06-26;1000;;\n"),
                new StringReader(String.join(";", SnapshotQualityChecker.COLUMNS) + "\n"
                        + "P9;1;0.1;0.1;100;0;0;0;0;10;0;0;0\n"),
                new StringReader("role;week;availableHours\nDEVELOPMENT;1;40\n"),
                "zweiter Import");

        assertThat(projectRepository.findAll()).extracting("id").containsExactly("P9");
        assertThat(snapshotRepository.count()).isEqualTo(1);
        assertThat(capacityRepository.count()).isEqualTo(1);
    }

    @Test
    void formallyInvalidFileAbortsImportAndKeepsPreviousData() {
        assertThatThrownBy(() -> importService.importCsv(
                new StringReader("id;name\nP9;Neu\n"),
                new StringReader(""),
                new StringReader(""),
                "kaputt"))
                .isInstanceOf(CsvFormatException.class)
                .hasMessageContaining("fehlende Spalten");

        assertThat(projectRepository.count()).isEqualTo(2);
    }
}
