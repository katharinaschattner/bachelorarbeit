package at.technikum.wi23b097.fruehwarnsystem.indicator;

import at.technikum.wi23b097.fruehwarnsystem.data.CapacityQualityChecker;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvRow;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvTableReader;
import at.technikum.wi23b097.fruehwarnsystem.data.ImportReport;
import at.technikum.wi23b097.fruehwarnsystem.data.ProjectCsvMapper;
import at.technikum.wi23b097.fruehwarnsystem.data.SnapshotQualityChecker;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratorSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Konsistenz zwischen Indikatorberechnung und Grundwahrheit des Generators: Auf fehlerfreien Daten ergibt die
 * Definition des kritischen Zustands (Konzept 5.1, ab der 5. Projektwoche) mit den berechneten Indikatoren genau
 * die criticalWeek aus scenarios.csv (FA-02, TA-11).
 */
class GroundTruthConsistencyTest {

    @Test
    void indicatorsReproduceCriticalWeekOnCleanData(@TempDir Path directory) throws IOException {
        GeneratorSettings clean = new GeneratorSettings(42, directory, 300, 25, 20, 0.37, 40, 0.0, 0.0);
        new SyntheticDataService(clean).generate(directory);
        Path dataset = directory.resolve("historical");

        ImportReport report = new ImportReport("test", Instant.EPOCH);
        List<Project> projects = ProjectCsvMapper.map(read(dataset, ProjectCsvMapper.FILE_NAME, ProjectCsvMapper.COLUMNS), report);
        Set<String> ids = projects.stream().map(Project::getId).collect(Collectors.toSet());
        List<WeeklySnapshot> snapshots = SnapshotQualityChecker.check(
                read(dataset, SnapshotQualityChecker.FILE_NAME, SnapshotQualityChecker.COLUMNS), ids, "test",
                Instant.EPOCH, report);
        RoleLoadTable roleLoads = RoleLoadTable.build(snapshots, CapacityQualityChecker.check(
                read(dataset, CapacityQualityChecker.FILE_NAME, CapacityQualityChecker.COLUMNS), "test",
                Instant.EPOCH, report));
        Map<String, List<WeeklySnapshot>> byProject = snapshots.stream()
                .collect(Collectors.groupingBy(WeeklySnapshot::getProjectId));
        Map<String, String> criticalWeeks = read(dataset, "scenarios.csv", List.of("projectId", "criticalWeek")).stream()
                .collect(Collectors.toMap(row -> row.get("projectId"),
                        row -> row.get("criticalWeek") == null ? "" : row.get("criticalWeek")));

        for (Project project : projects) {
            List<IndicatorSet> sets = IndicatorCalculator.calculateAll(project, byProject.get(project.getId()), roleLoads);
            Integer firstCritical = null;
            for (int i = 4; i < sets.size() && firstCritical == null; i++) {
                IndicatorSet set = sets.get(i);
                if (set.get(IndicatorCode.SPI).value() < 0.8 || set.get(IndicatorCode.CPI).value() < 0.8
                        || set.get(IndicatorCode.DEFECT_BACKLOG).value() > 2.0) {
                    firstCritical = set.week();
                }
            }
            assertThat(firstCritical == null ? "" : firstCritical.toString())
                    .as(project.getId()).isEqualTo(criticalWeeks.get(project.getId()));
        }
    }

    private static List<CsvRow> read(Path dataset, String file, List<String> columns) throws IOException {
        try (Reader reader = Files.newBufferedReader(dataset.resolve(file), StandardCharsets.UTF_8)) {
            return CsvTableReader.read(reader, file, columns);
        }
    }
}
