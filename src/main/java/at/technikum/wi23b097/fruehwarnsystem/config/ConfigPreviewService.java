package at.technikum.wi23b097.fruehwarnsystem.config;

import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.domain.AssessmentRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersionRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacityRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshotRepository;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCalculator;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.WeekCalendar;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Vorschau einer geänderten Konfiguration für die aktuellste Woche des Portfolios, ohne etwas zu speichern.
 * <p>
 * Umsetzung FA-07 und H4 (Praxistauglichkeit: Auswirkung einer Änderung vor dem Speichern sichtbar): Verglichen
 * werden die gespeicherten Bewertungen der aktuellsten Woche mit einer Neuberechnung nach dem Entwurf (Gewichtsfaktoren
 * und Schwellen). Die Methode liest nur; Datenbankinhalte bleiben unverändert.
 */
@Service
public class ConfigPreviewService {

    /** Ein Projekt, das mit dem Entwurf die Stufe wechselt. */
    public record LevelChange(String projectId, String projectName, WarningLevel before, WarningLevel after,
                              double scoreBefore, double scoreAfter) {
    }

    /**
     * Ergebnis der Vorschau.
     *
     * @param countsBefore Anzahl Projekte je Stufe mit der aktuellen Konfiguration
     * @param countsAfter  Anzahl Projekte je Stufe mit dem Entwurf
     * @param changes      Projekte mit Stufenwechsel, nach neuer Stufe (absteigend) sortiert
     */
    public record Preview(int week, String weekLabel, Map<WarningLevel, Long> countsBefore,
                          Map<WarningLevel, Long> countsAfter, List<LevelChange> changes) {
    }

    private final AssessmentRepository assessmentRepository;
    private final ModelVersionRepository modelRepository;
    private final ProjectRepository projectRepository;
    private final WeeklySnapshotRepository snapshotRepository;
    private final RoleCapacityRepository capacityRepository;

    public ConfigPreviewService(AssessmentRepository assessmentRepository, ModelVersionRepository modelRepository,
                                ProjectRepository projectRepository, WeeklySnapshotRepository snapshotRepository,
                                RoleCapacityRepository capacityRepository) {
        this.assessmentRepository = assessmentRepository;
        this.modelRepository = modelRepository;
        this.projectRepository = projectRepository;
        this.snapshotRepository = snapshotRepository;
        this.capacityRepository = capacityRepository;
    }

    /**
     * @throws ConfigValidationException wenn der Entwurf ungültig ist
     */
    @Transactional(readOnly = true)
    public Optional<Preview> preview(ConfigDraft draft) {
        List<String> errors = draft.validate();
        if (!errors.isEmpty()) {
            throw new ConfigValidationException(errors);
        }
        List<Assessment> assessments = assessmentRepository.findAll();
        if (assessments.isEmpty()) {
            return Optional.empty();
        }
        int week = assessments.stream().mapToInt(Assessment::getWeek).max().orElseThrow();
        List<Assessment> current = assessments.stream().filter(a -> a.getWeek() == week)
                .sorted(Comparator.comparing(Assessment::getProjectId)).toList();
        ModelVersion model = modelRepository.findById(current.getFirst().getModelVersionId()).orElseThrow();
        // Nur zur Berechnung, wird nicht gespeichert
        ConfigVersion candidate = new ConfigVersion(Instant.EPOCH, "Vorschau", draft.yellowThreshold(),
                draft.redThreshold(), draft.trendWeeks(), draft.trendMinIncrease(), draft.completeFactors());

        List<Project> projects = projectRepository.findAll();
        List<WeeklySnapshot> snapshots = snapshotRepository.findAll();
        Map<String, List<IndicatorSet>> indicators = IndicatorCalculator.calculateDataset(projects, snapshots,
                capacityRepository.findAll());
        Map<String, String> names = projects.stream().collect(Collectors.toMap(Project::getId, Project::getName));

        Map<WarningLevel, Long> before = emptyCounts();
        Map<WarningLevel, Long> after = emptyCounts();
        List<LevelChange> changes = new ArrayList<>();
        for (Assessment assessment : current) {
            IndicatorSet set = indicators.get(assessment.getProjectId()).stream()
                    .filter(s -> s.week() == week).findFirst().orElseThrow();
            double score = RiskScorer.assess(model, candidate.getWeightFactors(), set).score();
            WarningLevel newLevel = candidate.levelFor(score);
            before.merge(assessment.getLevel(), 1L, Long::sum);
            after.merge(newLevel, 1L, Long::sum);
            if (newLevel != assessment.getLevel()) {
                changes.add(new LevelChange(assessment.getProjectId(), names.get(assessment.getProjectId()),
                        assessment.getLevel(), newLevel, assessment.getScore(), score));
            }
        }
        changes.sort(Comparator.comparing(LevelChange::after, Comparator.reverseOrder())
                .thenComparing(LevelChange::projectId));
        return Optional.of(new Preview(week, WeekCalendar.fromData(projects, snapshots).label(week), before, after,
                changes));
    }

    private static Map<WarningLevel, Long> emptyCounts() {
        Map<WarningLevel, Long> counts = new EnumMap<>(WarningLevel.class);
        for (WarningLevel level : WarningLevel.values()) {
            counts.put(level, 0L);
        }
        return counts;
    }
}
