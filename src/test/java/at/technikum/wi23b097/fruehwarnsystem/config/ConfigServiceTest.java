package at.technikum.wi23b097.fruehwarnsystem.config;

import at.technikum.wi23b097.fruehwarnsystem.audit.AuditFilter;
import at.technikum.wi23b097.fruehwarnsystem.audit.AuditService;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvImportService;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratorSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.domain.AssessmentRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersionRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelTrainingService;
import at.technikum.wi23b097.fruehwarnsystem.ui.ConfigurationView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Konfiguration ändern, Vorschau, Versionierung und Alerts nach einer Konfigurationsänderung
 * (FA-07, TA-05, TA-06, FA-04: jede Projektwoche nur einmal).
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:configtest")
class ConfigServiceTest {

    private static Path directory;

    @Autowired
    private ConfigService configService;
    @Autowired
    private ConfigPreviewService previewService;
    @Autowired
    private ConfigVersionRepository versionRepository;
    @Autowired
    private AssessmentRepository assessmentRepository;
    @Autowired
    private AlertRepository alertRepository;
    @Autowired
    private AuditService auditService;
    @Autowired
    private ModelTrainingService modelService;
    @Autowired
    private CsvImportService importService;

    private static final ConfigDraft STRICTER = new ConfigDraft(30.0, 50.0, 3, 10.0,
            Map.of(IndicatorCode.ROLE_LOAD, 0.5, IndicatorCode.SPI_TREND, 0.0));

    @BeforeEach
    void importOnce() throws IOException {
        if (directory == null) {
            directory = Files.createTempDirectory("config");
            new SyntheticDataService(GeneratorSettings.defaults()).generate(directory);
            modelService.ensureCurrentModel(directory.resolve("historical"));
            importService.importDirectory(directory.resolve("portfolio"));
        }
    }

    @Test
    void invalidChangesAreRejectedAndPreviewChangesNothing() {
        long versions = versionRepository.count();
        long audit = auditService.list(AuditFilter.none()).size();
        List<Double> scores = assessmentRepository.findAll().stream().map(Assessment::getScore).toList();
        long alerts = alertRepository.count();

        assertThatThrownBy(() -> configService.save(new ConfigDraft(70.0, 40.0, 3, 10.0, Map.of()), ActorRole.PMO,
                "Schwellen tauschen")).isInstanceOf(ConfigValidationException.class);
        assertThatThrownBy(() -> configService.save(STRICTER, null, "Strengere Schwellen gewünscht"))
                .isInstanceOf(ConfigValidationException.class).hasMessageContaining("Rolle");
        assertThatThrownBy(() -> configService.save(STRICTER, ActorRole.PMO, "zu kurz"))
                .isInstanceOf(ConfigValidationException.class).hasMessageContaining("10 Zeichen");

        ConfigPreviewService.Preview preview = previewService.preview(STRICTER).orElseThrow();
        assertThat(preview.countsAfter().get(WarningLevel.RED))
                .isGreaterThanOrEqualTo(preview.countsBefore().get(WarningLevel.RED));
        assertThat(preview.changes()).isNotEmpty();

        assertThat(versionRepository.count()).isEqualTo(versions);
        assertThat(auditService.list(AuditFilter.none())).hasSize((int) audit);
        assertThat(assessmentRepository.findAll().stream().map(Assessment::getScore).toList()).isEqualTo(scores);
        assertThat(alertRepository.count()).isEqualTo(alerts);
        assertThatThrownBy(() -> previewService.preview(new ConfigDraft(70.0, 40.0, 3, 10.0, Map.of())))
                .isInstanceOf(ConfigValidationException.class);
    }

    @Test
    void saveVersionsReassessesAndCreatesAlertsOnlyForTheLatestWeekOnce() {
        ConfigVersion first = configService.currentConfig().orElseThrow();
        int latestWeek = assessmentRepository.findAll().stream().mapToInt(Assessment::getWeek).max().orElseThrow();
        List<Long> alertsBefore = alertRepository.findAll().stream().map(Alert::getId).toList();

        ConfigVersion saved = configService.save(STRICTER, ActorRole.DIVISION_LEAD, "Strengere Schwellen für Q3");

        assertThat(saved.getId()).isGreaterThan(first.getId());
        assertThat(saved.getCreatedByRole()).isEqualTo(ActorRole.DIVISION_LEAD);
        assertThat(saved.factor(IndicatorCode.SPI_TREND)).isZero();
        assertThat(assessmentRepository.findAll()).allSatisfy(a -> assertThat(a.getConfigVersionId()).isEqualTo(saved.getId()));
        List<Alert> newAlerts = alertRepository.findAll().stream().filter(a -> !alertsBefore.contains(a.getId())).toList();
        assertThat(newAlerts).isNotEmpty().allSatisfy(alert -> {
            assertThat(alert.getWeek()).isEqualTo(latestWeek);
            assertThat(alert.getOrigin()).isEqualTo(Alert.Origin.CONFIG_CHANGE);
        });
        assertThat(auditService.list(new AuditFilter(AuditEntry.Category.CONFIG, null)).getFirst().getMessage())
                .contains("Rot ab 70 → 50").contains("Strengere Schwellen für Q3");

        // Jede Projektwoche nur einmal: erneuter Import erzeugt keine rückwirkenden Alerts
        long alertsAfterChange = alertRepository.count();
        importService.importDirectory(directory.resolve("portfolio"));
        assertThat(alertRepository.count()).isEqualTo(alertsAfterChange);

        // Startwerte überschreiben die in der Oberfläche gespeicherte Version nicht
        assertThat(configService.ensureCurrentConfig().getId()).isEqualTo(saved.getId());

        ConfigVersion restored = configService.restore(first.getId(), ActorRole.PMO, "Zurück zu den Standardwerten");
        assertThat(restored.getId()).isGreaterThan(saved.getId());
        assertThat(restored.hasSameSettings(first)).isTrue();
        assertThat(restored.getSource()).isEqualTo("Wiederherstellung von Version " + first.getId());
        assertThat(versionRepository.findById(saved.getId()).orElseThrow().getRedThreshold()).isEqualTo(50.0);
        assertThat(configService.versions().getFirst().differences()).contains("Rot ab 50 → 70");
    }

    @Test
    void configurationViewCanBeBuilt() {
        assertThatCode(() -> new ConfigurationView(configService, previewService, modelService))
                .doesNotThrowAnyException();
    }
}
