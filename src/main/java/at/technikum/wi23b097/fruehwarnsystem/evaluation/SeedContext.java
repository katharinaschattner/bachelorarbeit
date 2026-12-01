package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.data.CsvDatasetReader;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratorSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GroundTruth;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment.Partition;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCalculator;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelSettings;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelTrainer;
import at.technikum.wi23b097.fruehwarnsystem.scoring.Observation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Daten und Modell eines Evaluationslaufs für einen Seed.
 * <p>
 * Umsetzung TA-11 (Konzept Abschnitt 10): historische Daten mit dem Seed erzeugen, mit denselben Prüfregeln wie im
 * Betrieb einlesen ({@link CsvDatasetReader}), Indikatoren berechnen, auf den Trainingsprojekten (70 %) trainieren.
 * Ausgewertet wird auf den Testprojekten (30 %), die nicht ins Training eingehen.
 *
 * @param training      Trainingsbeobachtungen (Wochen vor criticalWeek)
 * @param test          Testbeobachtungen (Wochen vor criticalWeek)
 * @param indicators    Indikatoren aller Projekte für alle Wochen
 * @param register      Eintrag im Risikoregister je Projekt und Woche ({@code null} = nicht gepflegt)
 */
public record SeedContext(long seed, ModelSettings modelSettings, ModelVersion model, List<Observation> training,
                          List<Observation> test, Map<String, List<IndicatorSet>> indicators,
                          Map<String, GroundTruth> groundTruth, Map<String, Map<Integer, ManualRiskRating>> register,
                          Set<String> testProjects, Set<String> trainingProjects) {

    /** Erzeugt Daten und Modell für einen Seed (Arbeitsdateien in einem temporären Verzeichnis). */
    public static SeedContext build(long seed, ModelSettings base) {
        Path directory = null;
        try {
            directory = Files.createTempDirectory("evaluation-" + seed);
            new SyntheticDataService(GeneratorSettings.defaults().withSeed(seed)).generate(directory);
            Path historical = directory.resolve("historical");
            CsvDatasetReader.Dataset dataset = CsvDatasetReader.readDirectory(historical, Instant.EPOCH);
            Map<String, List<IndicatorSet>> indicators = IndicatorCalculator.calculateDataset(dataset.projects(),
                    dataset.snapshots(), dataset.capacities());
            Map<String, GroundTruth> truth = GroundTruth.read(historical);
            ModelSettings settings = new ModelSettings(seed, base.learningRate(), base.iterations(), base.l2Strength(),
                    base.horizonWeeks(), base.testShare());
            ModelTrainer.Result result = ModelTrainer.train(indicators, truth, settings, Instant.EPOCH, "Evaluation");
            Map<String, Map<Integer, ManualRiskRating>> register = new HashMap<>();
            for (WeeklySnapshot snapshot : dataset.snapshots()) {
                register.computeIfAbsent(snapshot.getProjectId(), id -> new HashMap<>())
                        .put(snapshot.getWeek(), snapshot.getManualRiskRating());
            }
            return new SeedContext(seed, settings, result.model(), result.training(), result.test(), indicators, truth,
                    register, result.model().projectIds(Partition.TEST), result.model().projectIds(Partition.TRAINING));
        } catch (IOException e) {
            throw new UncheckedIOException("Evaluationsdaten für Seed " + seed + " nicht erzeugbar", e);
        } finally {
            deleteQuietly(directory);
        }
    }

    /** Trainiert auf denselben Daten mit einer anderen L2-Stärke (H2-Vergleich). */
    public ModelVersion retrain(double l2Strength) {
        ModelSettings settings = new ModelSettings(seed, modelSettings.learningRate(), modelSettings.iterations(),
                l2Strength, modelSettings.horizonWeeks(), modelSettings.testShare());
        return ModelTrainer.train(indicators, groundTruth, settings, Instant.EPOCH, "Evaluation").model();
    }

    /** Verläufe der Projekte einer Partition (alle Wochen, auch nach criticalWeek, für Falschalarme). */
    public List<ProjectHistory> histories(Set<String> projectIds) {
        List<ProjectHistory> histories = new ArrayList<>();
        projectIds.stream().sorted().forEach(id -> histories.add(new ProjectHistory(id, groundTruth.get(id),
                indicators.get(id), register.getOrDefault(id, Map.of()))));
        return histories;
    }

    /**
     * Verlauf eines Projekts.
     *
     * @param register Eintrag im Risikoregister je Woche
     */
    public record ProjectHistory(String projectId, GroundTruth truth, List<IndicatorSet> weeks,
                                 Map<Integer, ManualRiskRating> register) {
    }

    /** Löscht ein temporäres Arbeitsverzeichnis; Fehler beim Aufräumen werden ignoriert. */
    static void deleteQuietly(Path directory) {
        if (directory == null) {
            return;
        }
        try (Stream<Path> files = Files.walk(directory)) {
            files.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException e) {
            // Temporäre Dateien; Aufräumen ist nicht kritisch
        }
    }
}
