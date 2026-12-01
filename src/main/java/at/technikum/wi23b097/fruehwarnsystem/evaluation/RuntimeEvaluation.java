package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.alert.AlertGenerator;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvDatasetReader;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratorSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCalculator;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ProjectAssessor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * TA-08 – Dauer einer Neubewertung von {@code projects} Projekten (Konzept Abschnitt 10).
 * <p>
 * Gemessen wird die vollständige Berechnung ohne Datenbank: Indikatoren aller Projekte und Wochen, Bewertung,
 * Stufe, Trend, Referenzverfahren und Alerts. Nach einem Aufwärmlauf werden {@code runs} Läufe gemessen; berichtet
 * wird der Median. Der Speicheraufwand in der Datenbank kommt im Betrieb hinzu (siehe Log der Anwendung).
 */
public final class RuntimeEvaluation {

    /** Messergebnis: Bewertungen je Lauf und Dauer je Lauf in Millisekunden. */
    public record Result(int projects, int assessments, List<Double> millis) {

        public double medianMillis() {
            return Stats.median(millis);
        }
    }

    private RuntimeEvaluation() {
    }

    public static Result measure(long seed, int projects, int runs, ModelVersion model, ConfigVersion config) {
        Path directory = null;
        try {
            directory = Files.createTempDirectory("runtime");
            // Standardeinstellungen des Generators, nur mit dem Seed und der Anzahl Portfolioprojekte der Messung
            GeneratorSettings defaults = GeneratorSettings.defaults().withSeed(seed);
            GeneratorSettings settings = new GeneratorSettings(seed, directory, defaults.historicalProjects(), projects,
                    defaults.portfolioWeeks(), defaults.projectScenarioShare(), defaults.bottleneckEveryWeeks(),
                    defaults.missingValueRate(), defaults.outlierRate());
            new SyntheticDataService(settings).generate(directory);
            CsvDatasetReader.Dataset dataset = CsvDatasetReader.readDirectory(directory.resolve("portfolio"),
                    Instant.EPOCH);
            int assessments = reassess(dataset, model, config);
            List<Double> millis = new ArrayList<>();
            for (int run = 0; run < runs; run++) {
                long start = System.nanoTime();
                reassess(dataset, model, config);
                millis.add((System.nanoTime() - start) / 1_000_000.0);
            }
            return new Result(dataset.projects().size(), assessments, millis);
        } catch (IOException e) {
            throw new UncheckedIOException("Laufzeitmessung nicht möglich", e);
        } finally {
            SeedContext.deleteQuietly(directory);
        }
    }

    private static int reassess(CsvDatasetReader.Dataset dataset, ModelVersion model, ConfigVersion config) {
        Map<String, List<IndicatorSet>> indicators = IndicatorCalculator.calculateDataset(dataset.projects(),
                dataset.snapshots(), dataset.capacities());
        int count = 0;
        for (List<IndicatorSet> sets : indicators.values()) {
            List<ProjectAssessor.WeekAssessment> weeks = ProjectAssessor.assess(sets, model, config);
            AlertGenerator.increases(weeks.stream()
                    .map(week -> new AlertGenerator.WeekLevel(week.risk().week(), week.level())).toList());
            count += weeks.size();
        }
        return count;
    }
}
