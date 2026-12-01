package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.data.CsvDatasetReader;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratorSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GroundTruth;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.domain.IndicatorParameter;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment.Partition;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCalculator;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Training auf den synthetischen historischen Projekten: Determinismus (FA-06), exakte Beiträge (FA-08),
 * Score-Bereich, Trennung von Training und Test (FA-20) und gespeicherte Versionsangaben (TA-05).
 */
class ModelTrainerTest {

    private static Map<String, List<IndicatorSet>> indicators;
    private static Map<String, GroundTruth> groundTruth;
    private static ModelTrainer.Result result;

    @BeforeAll
    static void trainOnGeneratedData() throws IOException {
        Path directory = Files.createTempDirectory("training");
        new SyntheticDataService(GeneratorSettings.defaults()).generate(directory);
        Path historical = directory.resolve("historical");
        CsvDatasetReader.Dataset dataset = CsvDatasetReader.readDirectory(historical, Instant.EPOCH);
        indicators = IndicatorCalculator.calculateDataset(dataset.projects(), dataset.snapshots(), dataset.capacities());
        groundTruth = GroundTruth.read(historical);
        result = ModelTrainer.train(indicators, groundTruth, ModelSettings.defaults(), Instant.EPOCH, "test");
    }

    @Test
    void trainingTwiceGivesIdenticalWeights() {
        ModelVersion second = ModelTrainer.train(indicators, groundTruth, ModelSettings.defaults(), Instant.EPOCH,
                "test").model();
        ModelVersion first = result.model();

        assertThat(second.getIntercept()).isEqualTo(first.getIntercept());
        for (IndicatorCode code : IndicatorCode.values()) {
            assertThat(second.parameter(code).getWeight()).as(code.name()).isEqualTo(first.parameter(code).getWeight());
            assertThat(second.parameter(code).getMean()).isEqualTo(first.parameter(code).getMean());
        }
        assertThat(second.getAuc()).isEqualTo(first.getAuc());
    }

    @Test
    void contributionsSumExactlyToLogitAndScoreIsBetweenZeroAndHundred() {
        for (Observation observation : result.test()) {
            RiskAssessment assessment = RiskScorer.assess(result.model(), observation.indicators());
            double sum = assessment.intercept()
                    + assessment.contributions().stream().mapToDouble(FactorContribution::contribution).sum();
            assertThat(sum).isCloseTo(assessment.logit(), within(1e-9));
            assertThat(assessment.score()).isBetween(0.0, 100.0);
            assertThat(assessment.contributions().stream().mapToDouble(FactorContribution::riskPoints).sum())
                    .isCloseTo(assessment.score() - assessment.baseScore(), within(1e-9));
        }
    }

    @Test
    void allIndicatorWeightsAreNonNegativeWithDefaultSettings() {
        assertThat(result.model().getL2Strength()).isEqualTo(0.1);
        for (IndicatorParameter parameter : result.model().getParameters()) {
            assertThat(parameter.getWeight()).as(parameter.getCode().name()).isGreaterThanOrEqualTo(0.0);
        }
        assertThat(ModelTrainer.negativeWeights(result.model())).isEmpty();
    }

    @Test
    void negativeWeightsAreDetectedWithoutRegularization() {
        ModelSettings withoutL2 = new ModelSettings(42, ModelSettings.DEFAULT_LEARNING_RATE,
                ModelSettings.DEFAULT_ITERATIONS, 0.0, 4, 0.3);

        ModelVersion model = ModelTrainer.train(indicators, groundTruth, withoutL2, Instant.EPOCH, "test").model();

        // Ohne Regularisierung erhält ein korrelierter Termin-Indikator ein negatives Gewicht (je nach Daten SPI
        // oder SPI_TREND, siehe eval/l2_comparison.csv); das muss erkannt werden.
        assertThat(ModelTrainer.negativeWeights(model)).isNotEmpty()
                .allSatisfy(code -> assertThat(code.getDimension()).isEqualTo(IndicatorCode.Dimension.SCHEDULE));
    }

    @Test
    void trainingAndTestProjectsAreDisjointAndAboutThirtyPercentAreTest() {
        ModelVersion model = result.model();
        Set<String> test = model.projectIds(Partition.TEST);
        Set<String> training = model.projectIds(Partition.TRAINING);

        assertThat(test).doesNotContainAnyElementsOf(training);
        assertThat(test.size() + training.size()).isEqualTo(300);
        assertThat(test.size()).isBetween(85, 95);
        assertThat(result.training()).allSatisfy(o -> assertThat(training).contains(o.projectId()));
        assertThat(result.test()).allSatisfy(o -> assertThat(test).contains(o.projectId()));
    }

    @Test
    void modelVersionStoresSettingsCountsAndMetrics() {
        ModelVersion model = result.model();

        assertThat(model.getLearningRate()).isEqualTo(ModelSettings.DEFAULT_LEARNING_RATE);
        assertThat(model.getIterations()).isEqualTo(ModelSettings.DEFAULT_ITERATIONS);
        assertThat(model.getL2Strength()).isEqualTo(ModelSettings.DEFAULT_L2_STRENGTH);
        assertThat(model.getSeed()).isEqualTo(42);
        assertThat(model.getPositiveClassWeight()).isGreaterThan(model.getNegativeClassWeight());
        assertThat(model.getParameters()).extracting(IndicatorParameter::getCode).containsExactly(IndicatorCode.values());
        assertThat(model.getTrainingObservations()).isEqualTo(result.training().size());
        assertThat(model.getTestPositives()).isPositive();
        assertThat(model.getAuc()).isBetween(0.5, 1.0);
        // SPI_TREND ist in jeder ersten Projektwoche nicht berechenbar
        assertThat(model.parameter(IndicatorCode.SPI_TREND).getImputedCount()).isPositive();
    }
}
