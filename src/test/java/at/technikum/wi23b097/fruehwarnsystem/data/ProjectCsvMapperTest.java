package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests zum Einlesen und Prüfen der Projektstammdaten (TA-01, TA-03). */
class ProjectCsvMapperTest {

    private static final String HEADER = String.join(";", ProjectCsvMapper.COLUMNS) + "\n";

    private final ImportReport report = new ImportReport("test", Instant.EPOCH);

    private List<Project> map(String body) {
        List<CsvRow> rows = CsvTableReader.read(new StringReader(HEADER + body), ProjectCsvMapper.FILE_NAME,
                ProjectCsvMapper.COLUMNS);
        return ProjectCsvMapper.map(rows, report);
    }

    @Test
    void validRowIsMapped() {
        List<Project> projects = map("P1;Portal;Fiktiv AG;2026-01-05;2026-06-26;250000;2400\n");

        assertThat(projects).hasSize(1);
        Project project = projects.get(0);
        assertThat(project.getId()).isEqualTo("P1");
        assertThat(project.getStartDate()).isEqualTo(LocalDate.of(2026, 1, 5));
        assertThat(project.getBudget()).isEqualTo(250000.0);
        assertThat(report.getIssues()).isEmpty();
    }

    @Test
    void optionalFieldsMayBeEmpty() {
        List<Project> projects = map("P1;Portal;;2026-01-05;2026-06-26;250000;\n");

        assertThat(projects.get(0).getClient()).isNull();
        assertThat(projects.get(0).getPlannedEffortHours()).isNull();
    }

    @Test
    void rowsWithMissingOrContradictoryMasterDataAreRejected() {
        List<Project> projects = map("""
                P1;Portal;X;2026-01-05;2026-06-26;;100
                P2;Portal;X;2026-06-05;2026-01-26;1000;100
                P3;Portal;X;05.01.2026;2026-06-26;1000;100
                P4;Portal;X;2026-01-05;2026-06-26;0;100
                P5;Portal;X;2026-01-05;2026-06-26;1000;100
                P5;Doppelt;X;2026-01-05;2026-06-26;1000;100
                """);

        assertThat(projects).extracting(Project::getId).containsExactly("P5");
        assertThat(report.getErrorCount()).isEqualTo(5);
    }
}
