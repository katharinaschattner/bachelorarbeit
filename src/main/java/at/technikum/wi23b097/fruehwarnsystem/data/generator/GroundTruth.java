package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.data.CsvRow;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvTableReader;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/**
 * Grundwahrheit eines synthetischen Projekts aus {@code scenarios.csv} (Konzept Abschnitt 7).
 * <p>
 * Umsetzung TA-11 und FA-20 (teilw.): Grundlage der Zielgröße beim Training und der Evaluation (H3).
 *
 * @param criticalWeek erste Woche im kritischen Zustand oder {@code null}
 */
public record GroundTruth(String projectId, Scenario scenario, Integer triggerWeek, Integer criticalWeek) {

    /** Liest {@code scenarios.csv} eines Datensatzverzeichnisses, sortiert nach Projekt-ID. */
    public static Map<String, GroundTruth> read(Path datasetDirectory) {
        Path file = datasetDirectory.resolve(DatasetExporter.SCENARIOS_FILE);
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Map<String, GroundTruth> result = new TreeMap<>();
            for (CsvRow row : CsvTableReader.read(reader, DatasetExporter.SCENARIOS_FILE, DatasetExporter.SCENARIO_COLUMNS)) {
                result.put(row.get("projectId"), new GroundTruth(row.get("projectId"),
                        Scenario.valueOf(row.get("scenario")), integer(row.get("triggerWeek")),
                        integer(row.get("criticalWeek"))));
            }
            return result;
        } catch (IOException e) {
            throw new UncheckedIOException("Lesen von " + file + " fehlgeschlagen", e);
        }
    }

    private static Integer integer(String value) {
        return value == null ? null : Integer.valueOf(value);
    }
}
