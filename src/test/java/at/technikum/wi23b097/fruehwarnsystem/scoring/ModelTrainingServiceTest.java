package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratorSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersionRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment.Partition;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Training über den Service, Speicherung, erneutes Laden und Versionierung der Modelle (TA-05, FA-06). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:modeltest")
class ModelTrainingServiceTest {

    @Autowired
    private ModelTrainingService service;
    @Autowired
    private ModelVersionRepository repository;

    @Test
    void modelIsStoredReusedWhileCurrentAndRetrainedWhenTrainingDataChange() throws IOException {
        Path directory = Files.createTempDirectory("model");
        new SyntheticDataService(GeneratorSettings.defaults()).generate(directory);
        Path historical = directory.resolve("historical");

        ModelTrainingService.CurrentModel first = service.ensureCurrentModel(historical);
        ModelVersion loaded = service.currentModel().orElseThrow();
        assertThat(first.newlyTrained()).isTrue();
        assertThat(loaded.getId()).isEqualTo(first.model().getId());
        assertThat(loaded.getIntercept()).isEqualTo(first.model().getIntercept());
        for (IndicatorCode code : IndicatorCode.values()) {
            assertThat(loaded.parameter(code).getWeight()).isEqualTo(first.model().parameter(code).getWeight());
        }
        assertThat(loaded.projectIds(Partition.TEST)).isEqualTo(first.model().projectIds(Partition.TEST));
        assertThat(loaded.getTrainingDataHash()).hasSize(64);
        assertThat(loaded.getLogicVersion()).isEqualTo(ModelTrainer.LOGIC_VERSION);

        ModelTrainingService.CurrentModel again = service.ensureCurrentModel(historical);
        assertThat(again.newlyTrained()).isFalse();
        assertThat(again.model().getId()).isEqualTo(first.model().getId());

        Files.writeString(historical.resolve("scenarios.csv"), "\n", StandardOpenOption.APPEND);
        ModelTrainingService.CurrentModel changed = service.ensureCurrentModel(historical);
        assertThat(changed.newlyTrained()).isTrue();
        assertThat(changed.model().getId()).isGreaterThan(first.model().getId());
        assertThat(repository.count()).isEqualTo(2);
    }

    @Test
    void changedSettingsAreDetected() {
        ModelVersion model = new ModelVersion(Instant.EPOCH, "test", 42, 0.1, 3000, 0.1, 4, 0.3);
        model.setProvenance("abc", ModelTrainer.LOGIC_VERSION);

        assertThat(ModelTrainingService.differences(model, ModelSettings.defaults(), "abc")).isEmpty();
        assertThat(ModelTrainingService.differences(model, new ModelSettings(42, 0.1, 3000, 0.01, 4, 0.3), "abc"))
                .containsExactly("L2-Stärke");
        assertThat(ModelTrainingService.differences(model, ModelSettings.defaults(), "xyz"))
                .containsExactly("Trainingsdaten");
    }
}
