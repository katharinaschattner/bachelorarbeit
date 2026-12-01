package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.alert.AlertGenerator;
import at.technikum.wi23b097.fruehwarnsystem.alert.AlertGenerator.LevelIncrease;
import at.technikum.wi23b097.fruehwarnsystem.alert.AlertGenerator.WeekLevel;
import at.technikum.wi23b097.fruehwarnsystem.audit.AuditService;
import at.technikum.wi23b097.fruehwarnsystem.config.ConfigChangedEvent;
import at.technikum.wi23b097.fruehwarnsystem.config.ConfigService;
import at.technikum.wi23b097.fruehwarnsystem.data.DataImportedEvent;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertEvaluation;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertEvaluationRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.domain.AssessmentRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacityRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshotRepository;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCalculator;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ProjectAssessor.WeekAssessment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Bewertet alle Projekte des gespeicherten Datenstands neu und legt Alerts an.
 * <p>
 * Umsetzung FA-01 (automatisch nach jedem Import), FA-03, FA-04, FA-05, FA-06, TA-03, TA-05, TA-06 (teilw.),
 * TA-08 (Dauer wird gemessen) und TA-11 (Referenzverfahren je Woche gespeichert). Ablauf:
 * <ol>
 *     <li>Indikatoren aller Projekte für alle Wochen berechnen.</li>
 *     <li>Je Woche mit der aktuellen Modell- und Konfigurationsversion bewerten (Score, Stufe, Trend,
 *     Unsicherheit, Datenqualitätswarnung, Referenzverfahren).</li>
 *     <li>Bisherige Bewertungen durch die neuen ersetzen.</li>
 *     <li>Alerts für jeden Wechsel in eine höhere Stufe anlegen, sofern es (projectId, Woche, Stufe) noch nicht
 *     gibt und die Woche nach dem Anlass ausgewertet werden darf ({@link Trigger}: jede Projektwoche nur einmal,
 *     nach einer Konfigurationsänderung nur die aktuellste Woche). Bestehende Alerts und ihre Entscheidungen werden
 *     nie gelöscht oder verändert.</li>
 * </ol>
 * Ohne Modellversion wird nicht bewertet (keine Bewertung ohne Erklärung, TA-04).
 */
@Service
public class AssessmentService {

    private static final Logger LOG = LoggerFactory.getLogger(AssessmentService.class);

    /** Ergebnis einer Neubewertung. */
    public record Result(int assessments, int newAlerts, long durationMillis, Long modelVersionId,
                         Long configVersionId) {
    }

    private final ProjectRepository projectRepository;
    private final WeeklySnapshotRepository snapshotRepository;
    private final RoleCapacityRepository capacityRepository;
    private final AssessmentRepository assessmentRepository;
    private final AlertRepository alertRepository;
    private final AlertEvaluationRepository evaluationRepository;
    private final ModelTrainingService modelService;
    private final ConfigService configService;
    private final AuditService auditService;
    private final Clock clock;

    public AssessmentService(ProjectRepository projectRepository, WeeklySnapshotRepository snapshotRepository,
                             RoleCapacityRepository capacityRepository, AssessmentRepository assessmentRepository,
                             AlertRepository alertRepository, AlertEvaluationRepository evaluationRepository,
                             ModelTrainingService modelService,
                             ConfigService configService, AuditService auditService, Clock clock) {
        this.projectRepository = projectRepository;
        this.snapshotRepository = snapshotRepository;
        this.capacityRepository = capacityRepository;
        this.assessmentRepository = assessmentRepository;
        this.alertRepository = alertRepository;
        this.evaluationRepository = evaluationRepository;
        this.modelService = modelService;
        this.configService = configService;
        this.auditService = auditService;
        this.clock = clock;
    }

    /** Neubewertung nach jedem Import (FA-01); läuft in der Transaktion des Imports. */
    @EventListener
    public void onDataImported(DataImportedEvent event) {
        reassessAll(Trigger.IMPORT);
    }

    /** Neubewertung nach einer in der Oberfläche gespeicherten Konfiguration (FA-07). */
    @EventListener
    public void onConfigChanged(ConfigChangedEvent event) {
        reassessAll(Trigger.CONFIG_CHANGE);
    }

    /** Neubewertung des gespeicherten Datenstands ohne Import (z. B. beim Start). */
    @Transactional
    public Optional<Result> reassessAll() {
        return reassessAll(Trigger.IMPORT);
    }

    /**
     * Anlass der Neubewertung; bestimmt, für welche Wochen Alerts entstehen dürfen (festgelegt 2026-10-26).
     * <ul>
     *     <li>{@link #IMPORT}: nur für Projektwochen, die noch nie ausgewertet wurden.</li>
     *     <li>{@link #CONFIG_CHANGE}: nur für die aktuellste Woche und nur, wenn ein Projekt dort durch die Änderung
     *     eine höhere Stufe erreicht als vorher; die Alerts werden als „durch Konfigurationsänderung“ gekennzeichnet.
     *     Vergangene Wochen erhalten keine rückwirkenden Alerts.</li>
     * </ul>
     */
    public enum Trigger {
        IMPORT, CONFIG_CHANGE
    }

    @Transactional
    public Optional<Result> reassessAll(Trigger trigger) {
        long start = System.nanoTime();
        Optional<ModelVersion> model = modelService.currentModel();
        if (model.isEmpty()) {
            LOG.warn("Keine Modellversion vorhanden – Projekte werden nicht bewertet");
            return Optional.empty();
        }
        ConfigVersion config = configService.ensureCurrentConfig();
        Instant now = clock.instant();

        List<WeeklySnapshot> snapshots = snapshotRepository.findAll();
        Map<String, WeeklySnapshot> snapshotByKey = new HashMap<>();
        snapshots.forEach(snapshot -> snapshotByKey.put(key(snapshot.getProjectId(), snapshot.getWeek()), snapshot));
        Map<String, List<IndicatorSet>> indicators = IndicatorCalculator.calculateDataset(
                projectRepository.findAll(), snapshots, capacityRepository.findAll());

        Set<String> evaluated = new HashSet<>();
        evaluationRepository.findAll().forEach(evaluation ->
                evaluated.add(key(evaluation.getProjectId(), evaluation.getWeek())));
        int latestWeek = indicators.values().stream().flatMap(List::stream).mapToInt(IndicatorSet::week).max()
                .orElse(0);
        // Stufen der aktuellsten Woche vor der Neubewertung (Vergleichsbasis nach einer Konfigurationsänderung)
        Map<String, WarningLevel> levelsBefore = new HashMap<>();
        assessmentRepository.findAll().stream().filter(assessment -> assessment.getWeek() == latestWeek)
                .forEach(assessment -> levelsBefore.put(assessment.getProjectId(), assessment.getLevel()));

        List<Assessment> assessments = new ArrayList<>();
        List<Alert> newAlerts = new ArrayList<>();
        indicators.forEach((projectId, sets) -> {
            List<WeekAssessment> weeks = ProjectAssessor.assess(sets, model.get(), config);
            List<WeekLevel> levels = new ArrayList<>();
            Map<Integer, WeekAssessment> byWeek = new HashMap<>();
            for (WeekAssessment week : weeks) {
                RiskAssessment risk = week.risk();
                WeeklySnapshot snapshot = snapshotByKey.get(key(projectId, risk.week()));
                assessments.add(new Assessment(projectId, risk.week(), model.get().getId(), config.getId(),
                        risk.score(), risk.logit(), week.level(), week.trend(), risk.uncertain(),
                        risk.dataQualityWarning(), week.reference(), snapshot.getDataSource(),
                        snapshot.getImportedAt(), now));
                levels.add(new WeekLevel(risk.week(), week.level()));
                byWeek.put(risk.week(), week);
            }
            if (trigger == Trigger.CONFIG_CHANGE) {
                configChangeAlert(projectId, byWeek.get(latestWeek), levelsBefore.get(projectId), model.get(), config,
                        now).ifPresent(newAlerts::add);
                return;
            }
            for (LevelIncrease increase : AlertGenerator.increases(levels)) {
                if (!evaluated.contains(key(projectId, increase.week()))
                        && !alertRepository.existsByProjectIdAndWeekAndLevel(projectId, increase.week(),
                        increase.level())) {
                    RiskAssessment risk = byWeek.get(increase.week()).risk();
                    newAlerts.add(new Alert(projectId, increase.week(), increase.level(), increase.previous(),
                            risk.score(), risk.uncertain(), model.get().getId(), config.getId(), now));
                }
            }
        });
        List<AlertEvaluation> newEvaluations = assessments.stream()
                .filter(assessment -> !evaluated.contains(key(assessment.getProjectId(), assessment.getWeek())))
                .map(assessment -> new AlertEvaluation(assessment.getProjectId(), assessment.getWeek(), now,
                        config.getId()))
                .toList();

        assessmentRepository.deleteAllInBatch();
        assessmentRepository.saveAll(assessments);
        alertRepository.saveAll(newAlerts);
        evaluationRepository.saveAll(newEvaluations);
        for (Alert alert : newAlerts) {
            auditService.log(AuditEntry.Category.ALERT, "Alert #" + alert.getId(), alert.getProjectId(), null,
                    String.format(Locale.ROOT,
                    "Alert angelegt (%s): Projekt %s, Woche %d, %s → %s (Risikowert %s%s)",
                    alert.getOrigin().getLabel(), alert.getProjectId(), alert.getWeek(),
                    alert.getPreviousLevel() == null ? "keine Bewertung" : alert.getPreviousLevel().getLabel(),
                    alert.getLevel().getLabel(), ScoreFormat.text(alert.getScore()),
                    alert.isUncertain() ? ", unsicher" : ""));
        }

        long durationMillis = (System.nanoTime() - start) / 1_000_000;
        Result result = new Result(assessments.size(), newAlerts.size(), durationMillis, model.get().getId(),
                config.getId());
        auditService.log(AuditEntry.Category.ASSESSMENT, "Neubewertung", String.format(Locale.ROOT,
                "Neubewertung (%s): %d Projekte, %d Bewertungen, %d neue Alerts, %d ms (Modellversion %d, "
                        + "Konfigurationsversion %d)", trigger == Trigger.CONFIG_CHANGE ? "Konfigurationsänderung"
                        : "Import", indicators.size(), result.assessments(), result.newAlerts(), durationMillis,
                result.modelVersionId(), result.configVersionId()));
        LOG.info("Neubewertung: {} Projekte, {} Bewertungen, {} neue Alerts in {} ms", indicators.size(),
                result.assessments(), result.newAlerts(), durationMillis);
        return Optional.of(result);
    }

    /**
     * Alert nach einer Konfigurationsänderung: nur für die aktuellste Woche und nur, wenn das Projekt dort durch die
     * Änderung eine höhere Stufe erreicht als vorher (Vergleich derselben Woche vor und nach der Änderung).
     */
    private Optional<Alert> configChangeAlert(String projectId, WeekAssessment latest, WarningLevel before,
                                              ModelVersion model, ConfigVersion config, Instant now) {
        if (latest == null || latest.level() == WarningLevel.GREEN || !latest.level().isHigherThan(before)
                || alertRepository.existsByProjectIdAndWeekAndLevel(projectId, latest.risk().week(), latest.level())) {
            return Optional.empty();
        }
        RiskAssessment risk = latest.risk();
        return Optional.of(new Alert(projectId, risk.week(), latest.level(), before, risk.score(), risk.uncertain(),
                model.getId(), config.getId(), now, Alert.Origin.CONFIG_CHANGE));
    }

    private static String key(String projectId, int week) {
        return projectId + "/" + week;
    }
}
