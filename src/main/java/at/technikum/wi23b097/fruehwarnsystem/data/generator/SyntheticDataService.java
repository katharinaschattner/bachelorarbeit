package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.data.ProjectCsvMapper;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Synthetischer Datengenerator (Konzept Abschnitt 7): erzeugt den historischen Datensatz und das aktuelle
 * Portfolio als CSV-Dateien im Importformat des CSV-Imports.
 * <p>
 * Umsetzung TA-10 (keine personenbezogenen Daten, nur Rollen) und TA-11 (Szenarien mit Grundwahrheit).
 * Je Datensatz entsteht ein Verzeichnis mit {@code projects.csv}, {@code snapshots.csv},
 * {@code role_capacity.csv} (direkt importierbar), {@code scenarios.csv} (Grundwahrheit) und
 * {@code injected_errors.csv} (Protokoll der eingebauten Datenfehler).
 */
@Service
public class SyntheticDataService {

    private static final Logger LOG = LoggerFactory.getLogger(SyntheticDataService.class);

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setDelimiter(';')
            .setRecordSeparator("\n")
            .get();

    private final GeneratorSettings settings;

    public SyntheticDataService(GeneratorSettings settings) {
        this.settings = settings;
    }

    /** Kennzahlen eines erzeugten Datensatzes (für Log und Tests). */
    public record DatasetSummary(String name, Path directory, int projects, long problemCases,
                                 long affectedNotCritical, Map<Scenario, Long> scenarios) {

        @Override
        public String toString() {
            return String.format("%s: %d Projekte, %d Problemfälle (%.0f %%), %d betroffen, nicht kritisch; "
                            + "Szenarien %s → %s", name, projects, problemCases, 100.0 * problemCases / projects,
                    affectedNotCritical, scenarios, directory);
        }
    }

    /** Erzeugt beide Datensätze unter {@link GeneratorSettings#outputDirectory()}. */
    public List<DatasetSummary> generate() {
        return generate(settings.outputDirectory());
    }

    /** Erzeugt beide Datensätze unter dem angegebenen Verzeichnis (bestehende Dateien werden überschrieben). */
    public List<DatasetSummary> generate(Path outputDirectory) {
        List<DatasetSummary> summaries = List.of(
                write(DatasetSpec.historical(settings), outputDirectory),
                write(DatasetSpec.portfolio(settings), outputDirectory));
        summaries.forEach(summary -> LOG.info("Synthetische Daten erzeugt – {}", summary));
        return summaries;
    }

    /** Erzeugt einen Datensatz im Speicher (ohne Datenfehler); für Tests und die Evaluation. */
    public GeneratedDataset generateDataset(boolean portfolio) {
        DatasetSpec spec = portfolio ? DatasetSpec.portfolio(settings) : DatasetSpec.historical(settings);
        return DatasetGenerator.generate(spec, settings);
    }

    public Path historicalDirectory() {
        return settings.outputDirectory().resolve(DatasetSpec.historical(settings).name());
    }

    public boolean historicalExists() {
        return Files.exists(historicalDirectory().resolve(DatasetExporter.SCENARIOS_FILE));
    }

    public Path portfolioDirectory() {
        return settings.outputDirectory().resolve(DatasetSpec.portfolio(settings).name());
    }

    public boolean portfolioExists() {
        return Files.exists(portfolioDirectory().resolve(ProjectCsvMapper.FILE_NAME));
    }

    private DatasetSummary write(DatasetSpec spec, Path outputDirectory) {
        GeneratedDataset dataset = DatasetGenerator.generate(spec, settings);
        CsvTable snapshots = DatasetExporter.snapshots(dataset);
        CsvTable capacities = DatasetExporter.capacities(dataset);
        CsvTable injected = DataQualityInjector.inject(snapshots, capacities, settings, spec.seed());

        Path directory = outputDirectory.resolve(spec.name());
        try {
            Files.createDirectories(directory);
            for (CsvTable table : List.of(DatasetExporter.projects(dataset), snapshots, capacities,
                    DatasetExporter.scenarios(dataset), injected)) {
                writeTable(directory, table);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Schreiben nach " + directory + " fehlgeschlagen", e);
        }

        Map<Scenario, Long> scenarios = new EnumMap<>(Scenario.class);
        dataset.projects().forEach(project -> scenarios.merge(project.scenario(), 1L, Long::sum));
        return new DatasetSummary(spec.name(), directory, dataset.projects().size(), dataset.problemCaseCount(),
                dataset.affectedNotCriticalCount(), scenarios);
    }

    private static void writeTable(Path directory, CsvTable table) throws IOException {
        try (Writer writer = Files.newBufferedWriter(directory.resolve(table.fileName()), StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, FORMAT)) {
            printer.printRecord(table.header());
            for (String[] row : table.rows()) {
                printer.printRecord((Object[]) row);
            }
        }
    }
}
