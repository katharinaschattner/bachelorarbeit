package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.domain.AssessmentRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersionRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersionRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacity;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacityRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshotRepository;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCalculator;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.RoleLoadTable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Stellt die Daten der Portfolio-Übersicht für eine gewählte Woche bereit.
 * <p>
 * Umsetzung FA-12 (Portfolio-Übersicht), FA-14 (teilw., Rollenengpässe), FA-21 (Datenstand) und TA-05
 * (Modell- und Konfigurationsversion der angezeigten Bewertungen). Die Rechenlogik liegt in
 * {@link PortfolioCalculator}.
 */
@Service
public class PortfolioService {

    /**
     * Stand des Portfolios in einer Woche.
     *
     * @param week       gewählte Datensatzwoche
     * @param weeks      alle Wochen mit Bewertungen (aufsteigend)
     * @param calendar   Umrechnung in Kalenderwochen
     * @param rows       Projekte dieser Woche, nach Risikowert absteigend
     * @param roleLoads  Auslastung je Rolle in dieser Woche
     * @param levelCounts Anzahl Projekte je Warnstufe
     * @param openAlerts  offene Alerts der Projekte, die in der gewählten Woche Daten haben
     * @param totalOpenAlerts alle offenen Alerts (wie in der Navigation)
     * @param horizonWeeks Prognosehorizont des Modells in Wochen (Spalte „KI-Warnstufe“)
     */
    public record PortfolioOverview(int week, List<Integer> weeks, WeekCalendar calendar, List<ProjectRow> rows,
                                    List<RoleLoadRow> roleLoads, Map<WarningLevel, Long> levelCounts,
                                    long openAlerts, long totalOpenAlerts, String dataSource, Instant importedAt, Long modelVersionId,
                                    Long configVersionId, int horizonWeeks) {
    }

    private final ProjectRepository projectRepository;
    private final WeeklySnapshotRepository snapshotRepository;
    private final RoleCapacityRepository capacityRepository;
    private final AssessmentRepository assessmentRepository;
    private final AlertRepository alertRepository;
    private final ModelVersionRepository modelRepository;
    private final ConfigVersionRepository configRepository;

    public PortfolioService(ProjectRepository projectRepository, WeeklySnapshotRepository snapshotRepository,
                            RoleCapacityRepository capacityRepository, AssessmentRepository assessmentRepository,
                            AlertRepository alertRepository, ModelVersionRepository modelRepository,
                            ConfigVersionRepository configRepository) {
        this.projectRepository = projectRepository;
        this.snapshotRepository = snapshotRepository;
        this.capacityRepository = capacityRepository;
        this.assessmentRepository = assessmentRepository;
        this.alertRepository = alertRepository;
        this.modelRepository = modelRepository;
        this.configRepository = configRepository;
    }

    /**
     * Portfolio in der gewählten Woche; ohne Angabe (oder bei unbekannter Woche) die aktuellste Woche.
     * Leer, solange es keine Bewertungen gibt.
     */
    @Transactional(readOnly = true)
    public Optional<PortfolioOverview> load(Integer requestedWeek) {
        List<Assessment> assessments = assessmentRepository.findAll();
        if (assessments.isEmpty()) {
            return Optional.empty();
        }
        List<Integer> weeks = assessments.stream().map(Assessment::getWeek).distinct().sorted().toList();
        int week = requestedWeek != null && weeks.contains(requestedWeek) ? requestedWeek : weeks.getLast();

        Map<String, Assessment> atWeek = new TreeMap<>();
        assessments.stream().filter(assessment -> assessment.getWeek() == week)
                .forEach(assessment -> atWeek.put(assessment.getProjectId(), assessment));
        Assessment any = atWeek.values().iterator().next();
        ModelVersion model = modelRepository.findById(any.getModelVersionId()).orElseThrow();
        ConfigVersion config = configRepository.findById(any.getConfigVersionId()).orElseThrow();

        List<Project> projects = projectRepository.findAll();
        List<WeeklySnapshot> snapshots = snapshotRepository.findAll();
        List<RoleCapacity> capacities = capacityRepository.findAll();
        Map<String, Integer> firstWeeks = new HashMap<>();
        snapshots.forEach(snapshot -> firstWeeks.merge(snapshot.getProjectId(), snapshot.getWeek(), Math::min));
        Map<String, IndicatorSet> indicatorsAtWeek = new HashMap<>();
        IndicatorCalculator.calculateDataset(projects, snapshots, capacities).forEach((projectId, sets) ->
                sets.stream().filter(set -> set.week() == week).findFirst()
                        .ifPresent(set -> indicatorsAtWeek.put(projectId, set)));

        List<Alert> alerts = alertRepository.findAll();
        List<ProjectRow> rows = PortfolioCalculator.rows(week, projects, atWeek, indicatorsAtWeek, firstWeeks, model,
                config, alerts);
        List<RoleLoadRow> roleLoads = PortfolioCalculator.roleLoads(week,
                RoleLoadTable.build(snapshots, capacities), atWeek.keySet());
        WeekCalendar calendar = WeekCalendar.fromData(projects, snapshots);

        return Optional.of(new PortfolioOverview(week, weeks, calendar, rows, roleLoads,
                PortfolioCalculator.countByLevel(rows), rows.stream().mapToLong(ProjectRow::openAlerts).sum(),
                alerts.stream().filter(alert -> alert.getStatus() == Alert.Status.OPEN).count(),
                any.getDataSource(), any.getImportedAt(), model.getId(), config.getId(), model.getHorizonWeeks()));
    }
}
