package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacity;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Liest einen CSV-Datensatz (Projekte, Wochenstände, Rollenkapazitäten) ein und prüft die Datenqualität, ohne
 * ihn zu speichern.
 * <p>
 * Umsetzung TA-01, TA-02 und TA-03. Wird vom Import ({@link CsvImportService}) und vom Modelltraining auf den
 * historischen Daten gemeinsam genutzt, damit beide dieselben Prüfregeln anwenden.
 */
public final class CsvDatasetReader {

    /** Geprüfter Datensatz mit Prüfbericht. */
    public record Dataset(List<Project> projects, List<WeeklySnapshot> snapshots, List<RoleCapacity> capacities,
                          ImportReport report) {
    }

    private CsvDatasetReader() {
    }

    /** Liest die drei Dateien aus einem Verzeichnis; Quelle ist der Verzeichnispfad. */
    public static Dataset readDirectory(Path directory, Instant importedAt) {
        try (Reader projects = open(directory, ProjectCsvMapper.FILE_NAME);
             Reader snapshots = open(directory, SnapshotQualityChecker.FILE_NAME);
             Reader capacities = open(directory, CapacityQualityChecker.FILE_NAME)) {
            return read(projects, snapshots, capacities, directory.toString(), importedAt);
        } catch (IOException e) {
            throw new UncheckedIOException("Lesen aus " + directory + " fehlgeschlagen", e);
        }
    }

    /**
     * Liest die drei CSV-Inhalte und prüft sie.
     *
     * @throws CsvFormatException wenn eine Datei formal ungültig ist
     */
    public static Dataset read(Reader projects, Reader snapshots, Reader capacities, String source,
                               Instant importedAt) {
        ImportReport report = new ImportReport(source, importedAt);
        List<CsvRow> projectRows = CsvTableReader.read(projects, ProjectCsvMapper.FILE_NAME, ProjectCsvMapper.COLUMNS);
        List<CsvRow> snapshotRows = CsvTableReader.read(snapshots, SnapshotQualityChecker.FILE_NAME,
                SnapshotQualityChecker.REQUIRED_COLUMNS);
        List<CsvRow> capacityRows = CsvTableReader.read(capacities, CapacityQualityChecker.FILE_NAME,
                CapacityQualityChecker.COLUMNS);

        List<Project> projectList = ProjectCsvMapper.map(projectRows, report);
        Set<String> projectIds = projectList.stream().map(Project::getId).collect(Collectors.toSet());
        List<WeeklySnapshot> snapshotList =
                SnapshotQualityChecker.check(snapshotRows, projectIds, source, importedAt, report);
        List<RoleCapacity> capacityList = CapacityQualityChecker.check(capacityRows, source, importedAt, report);
        report.setCounts(projectList.size(), snapshotList.size(), capacityList.size());
        return new Dataset(projectList, snapshotList, capacityList, report);
    }

    private static Reader open(Path directory, String fileName) throws IOException {
        return Files.newBufferedReader(directory.resolve(fileName), StandardCharsets.UTF_8);
    }
}
