package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.config.ConfigService;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvImportService;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratorSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.alert.AlertService;
import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertEventRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.domain.AssessmentRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntryRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshotRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Automatische Neubewertung nach dem Import (FA-01) mit Speicherung je Woche (TA-05), Alerts bei Stufenwechsel
 * (FA-04) und Re-Import ohne Duplikate und ohne Verlust von Entscheidungen, Kommentaren und Audit-Log
 * (Konzept Abschnitt 6, FA-16).
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:assessmenttest")
class AssessmentServiceTest {

    @Autowired
    private ModelTrainingService modelService;
    @Autowired
    private ConfigService configService;
    @Autowired
    private CsvImportService importService;
    @Autowired
    private AssessmentRepository assessmentRepository;
    @Autowired
    private AlertRepository alertRepository;
    @Autowired
    private AuditEntryRepository auditRepository;
    @Autowired
    private WeeklySnapshotRepository snapshotRepository;
    @Autowired
    private AlertService alertService;
    @Autowired
    private AlertEventRepository eventRepository;

    @Test
    void importTriggersAssessmentAndReimportKeepsAlertsDecisionsAndAuditLog() throws IOException {
        Path directory = Files.createTempDirectory("assessment");
        new SyntheticDataService(GeneratorSettings.defaults()).generate(directory);
        ModelVersion model = modelService.ensureCurrentModel(directory.resolve("historical")).model();

        importService.importDirectory(directory.resolve("portfolio"));

        ConfigVersion config = configService.currentConfig().orElseThrow();
        List<Assessment> assessments = assessmentRepository.findAll();
        assertThat(assessments).hasSize((int) snapshotRepository.count());
        assertThat(assessments).allSatisfy(assessment -> {
            assertThat(assessment.getModelVersionId()).isEqualTo(model.getId());
            assertThat(assessment.getConfigVersionId()).isEqualTo(config.getId());
            assertThat(assessment.getScore()).isBetween(0.0, 100.0);
            assertThat(assessment.getLevel()).isEqualTo(config.levelFor(assessment.getScore()));
            assertThat(assessment.getReferenceLevel()).isNotNull();
            assertThat(assessment.getDataSource()).isNotBlank();
        });

        List<Alert> alerts = alertRepository.findAll();
        assertThat(alerts).isNotEmpty().allSatisfy(alert ->
                assertThat(alert.getLevel().isHigherThan(alert.getPreviousLevel())).isTrue());
        Alert decided = alerts.getFirst();
        alertService.confirm(decided.getId(), ActorRole.PMO, "Mit Projektleitung besprochen");
        alertService.comment(decided.getId(), ActorRole.PROJECT_LEAD, "Maßnahmen werden außerhalb des Systems geplant");
        Alert dismissed = alerts.get(1);
        alertService.dismiss(dismissed.getId(), ActorRole.DIVISION_LEAD, "Bekannter Sondereffekt, kein Risiko");
        long auditEntries = auditRepository.count();
        assertThat(auditRepository.findByCategoryOrderById(AuditEntry.Category.ALERT)).hasSize(alerts.size());

        importService.importDirectory(directory.resolve("portfolio"));

        assertThat(alertRepository.count()).isEqualTo(alerts.size());
        Alert reloaded = alertRepository.findById(decided.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(Alert.Status.CONFIRMED);
        assertThat(reloaded.getDecisionReason()).isEqualTo("Mit Projektleitung besprochen");
        assertThat(reloaded.getDecidedByRole()).isEqualTo(ActorRole.PMO);
        assertThat(eventRepository.findByAlertIdOrderById(decided.getId())).hasSize(2);
        assertThat(alertRepository.findById(dismissed.getId()).orElseThrow().getStatus())
                .isEqualTo(Alert.Status.DISMISSED);
        assertThat(assessmentRepository.count()).isEqualTo(assessments.size());
        assertThat(auditRepository.count()).isGreaterThan(auditEntries);
    }
}
