package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.data.CapacityQualityChecker;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvRow;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvTableReader;
import at.technikum.wi23b097.fruehwarnsystem.data.ImportReport;
import at.technikum.wi23b097.fruehwarnsystem.data.ProjectCsvMapper;
import at.technikum.wi23b097.fruehwarnsystem.data.SnapshotQualityChecker;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacity;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Die erzeugten Dateien sind im Importformat importierbar, und die Datenqualitätsprüfung erkennt jeden
 * eingebauten Datenfehler – und nur diese (TA-01, TA-03, TA-11).
 */
class GeneratedDataImportTest {

    private static Path directory;

    @BeforeAll
    static void generate() throws IOException {
        directory = Files.createTempDirectory("generated");
        new SyntheticDataService(GeneratorSettings.defaults()).generate(directory);
    }

    private record Imported(List<Project> projects, List<WeeklySnapshot> snapshots, List<RoleCapacity> capacities,
                            ImportReport report) {
    }

    private static Imported importDataset(Path dataset) throws IOException {
        ImportReport report = new ImportReport(dataset.toString(), Instant.EPOCH);
        List<Project> projects = ProjectCsvMapper.map(
                read(dataset, ProjectCsvMapper.FILE_NAME, ProjectCsvMapper.COLUMNS), report);
        Set<String> ids = projects.stream().map(Project::getId).collect(Collectors.toSet());
        List<WeeklySnapshot> snapshots = SnapshotQualityChecker.check(
                read(dataset, SnapshotQualityChecker.FILE_NAME, SnapshotQualityChecker.COLUMNS),
                ids, "test", Instant.EPOCH, report);
        List<RoleCapacity> capacities = CapacityQualityChecker.check(
                read(dataset, CapacityQualityChecker.FILE_NAME, CapacityQualityChecker.COLUMNS),
                "test", Instant.EPOCH, report);
        return new Imported(projects, snapshots, capacities, report);
    }

    private static List<CsvRow> read(Path dataset, String file, List<String> columns) throws IOException {
        try (Reader reader = Files.newBufferedReader(dataset.resolve(file), StandardCharsets.UTF_8)) {
            return CsvTableReader.read(reader, file, columns);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"historical", "portfolio"})
    void generatedFilesImportWithoutRejectedRows(String name) throws IOException {
        Imported imported = importDataset(directory.resolve(name));

        assertThat(imported.report().getErrorCount()).isZero();
        assertThat(imported.report().getIssues()).isEmpty();
        assertThat(imported.projects()).hasSize(name.equals("historical") ? 300 : 25);
    }

    @ParameterizedTest
    @ValueSource(strings = {"historical", "portfolio"})
    void everyInjectedErrorIsFlaggedAndNothingElse(String name) throws IOException {
        Path dataset = directory.resolve(name);
        Imported imported = importDataset(dataset);
        List<CsvRow> injected = read(dataset, DataQualityInjector.FILE_NAME, DataQualityInjector.COLUMNS);
        assertThat(injected).isNotEmpty();

        Map<String, WeeklySnapshot> snapshots = imported.snapshots().stream()
                .collect(Collectors.toMap(s -> s.getProjectId() + "/" + s.getWeek(), Function.identity()));
        Map<String, RoleCapacity> capacities = imported.capacities().stream()
                .collect(Collectors.toMap(c -> c.getRole() + "/" + c.getWeek(), Function.identity()));

        for (CsvRow error : injected) {
            String key = error.get("key") + "/" + error.get("week");
            if (error.get("file").equals(CapacityQualityChecker.FILE_NAME)) {
                assertThat(capacities.get(key).getQualityIssue()).as(key).isNotNull();
                continue;
            }
            SnapshotField field = Arrays.stream(SnapshotField.values())
                    .filter(f -> f.getColumn().equals(error.get("column"))).findFirst().orElseThrow();
            WeeklySnapshot snapshot = snapshots.get(key);
            assertThat(snapshot.hasFlag(field, QualityIssueType.REPLACED)
                    || snapshot.hasFlag(field, QualityIssueType.UNKNOWN)).as(key + " " + field).isTrue();
            if (error.get("kind").equals("OUTLIER_COST_DROP")) {
                assertThat(snapshot.getQualityFlags()).anySatisfy(flag -> assertThat(flag.getMessage())
                        .contains("unplausibler Wert „" + error.get("writtenValue") + "“"));
            }
        }

        long valueFlags = imported.snapshots().stream().mapToLong(s -> s.getQualityFlags().size()).sum()
                + imported.capacities().stream().filter(c -> c.getQualityIssue() != null).count();
        assertThat(valueFlags).isEqualTo(injected.size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"historical", "portfolio"})
    void missingValueRateIsAboutTwoPercent(String name) throws IOException {
        Path dataset = directory.resolve(name);
        long cells = (long) read(dataset, SnapshotQualityChecker.FILE_NAME, SnapshotQualityChecker.COLUMNS).size()
                * SnapshotField.values().length
                + read(dataset, CapacityQualityChecker.FILE_NAME, CapacityQualityChecker.COLUMNS).size();
        long missing = read(dataset, DataQualityInjector.FILE_NAME, DataQualityInjector.COLUMNS).stream()
                .filter(row -> row.get("kind").equals("MISSING")).count();

        assertThat((double) missing / cells).isBetween(0.015, 0.025);
    }

    @ParameterizedTest
    @ValueSource(strings = {"historical", "portfolio"})
    void scenarioFileContainsGroundTruthForEveryProject(String name) throws IOException {
        List<CsvRow> scenarios = read(directory.resolve(name), DatasetExporter.SCENARIOS_FILE,
                DatasetExporter.SCENARIO_COLUMNS);

        assertThat(scenarios).hasSize(name.equals("historical") ? 300 : 25);
        assertThat(scenarios).allSatisfy(row -> {
            assertThat(Scenario.valueOf(row.get("scenario"))).isNotNull();
            if (row.get("bottleneckRole") != null) {
                assertThat(Role.valueOf(row.get("bottleneckRole"))).isNotNull();
            }
        });
    }
}
