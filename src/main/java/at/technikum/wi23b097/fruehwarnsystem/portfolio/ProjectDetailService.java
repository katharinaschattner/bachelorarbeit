package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.domain.AssessmentRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersionRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureDecisionRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersionRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacityRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshotRepository;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCalculator;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.measure.MeasureCatalog;
import at.technikum.wi23b097.fruehwarnsystem.measure.MeasureSuggester;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.FactorRow;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.HistoryPoint;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.IndicatorRow;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.RegisterComparison;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ExplanationFormatter;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskAssessment;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Stellt die Daten der Projektdetailansicht für ein Projekt und eine gewählte Woche bereit.
 * <p>
 * Umsetzung FA-13 (Projektdetailansicht), FA-05, FA-08, FA-10, FA-17 (teilw.), FA-21, TA-03, TA-04 und TA-05.
 * Dazu gehört die KI-Prognose ({@link AiForecastCalculator}) mit den Angaben zur Modellversion der Bewertung und
 * die Maßnahmenvorschläge der Woche mit den bisherigen Entscheidungen ({@link MeasureSuggester}, FA-16).
 * Die Erklärung wird mit der Modell- und Konfigurationsversion der gespeicherten Bewertung neu berechnet; sie ist
 * dadurch identisch mit der Bewertung (FA-06). Die Rechenlogik liegt in {@link ProjectDetailCalculator} und
 * {@link ChartConfigs}.
 */
@Service
public class ProjectDetailService {

    /** Alle Angaben der Projektdetailansicht in einer Woche. */
    public record ProjectDetail(Project project, int week, List<Integer> weeks, WeekCalendar calendar, int projectWeek,
                                int plannedWeeks, Assessment assessment, RiskAssessment risk, String explanation,
                                List<FactorRow> topFactors, List<FactorRow> allFactors, List<IndicatorRow> indicators,
                                List<String> qualityFlags, List<Alert> alerts, List<HistoryPoint> history,
                                RegisterComparison register, String uncertaintyReason, String dataQualityReason,
                                String historyChart, String factorChart, AiForecast forecast,
                                AiModelInfo modelInfo, MeasureSuggester.Overview measures) {
    }

    private final ProjectRepository projectRepository;
    private final WeeklySnapshotRepository snapshotRepository;
    private final RoleCapacityRepository capacityRepository;
    private final AssessmentRepository assessmentRepository;
    private final AlertRepository alertRepository;
    private final ModelVersionRepository modelRepository;
    private final ConfigVersionRepository configRepository;
    private final MeasureCatalog measureCatalog;
    private final MeasureDecisionRepository measureDecisionRepository;

    public ProjectDetailService(ProjectRepository projectRepository, WeeklySnapshotRepository snapshotRepository,
                                RoleCapacityRepository capacityRepository, AssessmentRepository assessmentRepository,
                                AlertRepository alertRepository, ModelVersionRepository modelRepository,
                                ConfigVersionRepository configRepository, MeasureCatalog measureCatalog,
                                MeasureDecisionRepository measureDecisionRepository) {
        this.projectRepository = projectRepository;
        this.snapshotRepository = snapshotRepository;
        this.capacityRepository = capacityRepository;
        this.assessmentRepository = assessmentRepository;
        this.alertRepository = alertRepository;
        this.modelRepository = modelRepository;
        this.configRepository = configRepository;
        this.measureCatalog = measureCatalog;
        this.measureDecisionRepository = measureDecisionRepository;
    }

    /**
     * Projekt in der gewählten Woche. Ohne Angabe die letzte bewertete Woche; liegt die gewählte Woche nach dem
     * Projektende, die letzte bewertete Woche davor. Leer, wenn es das Projekt oder Bewertungen nicht gibt.
     */
    @Transactional(readOnly = true)
    public Optional<ProjectDetail> load(String projectId, Integer requestedWeek) {
        Optional<Project> project = projectRepository.findById(projectId);
        List<Assessment> assessments = assessmentRepository.findByProjectIdOrderByWeek(projectId);
        if (project.isEmpty() || assessments.isEmpty()) {
            return Optional.empty();
        }
        List<Integer> weeks = assessments.stream().map(Assessment::getWeek).toList();
        int week = chooseWeek(weeks, requestedWeek);
        Assessment assessment = assessments.stream().filter(a -> a.getWeek() == week).findFirst().orElseThrow();
        ModelVersion model = modelRepository.findById(assessment.getModelVersionId()).orElseThrow();
        ConfigVersion config = configRepository.findById(assessment.getConfigVersionId()).orElseThrow();

        List<WeeklySnapshot> snapshots = snapshotRepository.findAll();
        IndicatorSet indicators = IndicatorCalculator.calculateDataset(projectRepository.findAll(), snapshots,
                        capacityRepository.findAll()).get(projectId).stream()
                .filter(set -> set.week() == week).findFirst().orElseThrow();
        List<WeeklySnapshot> ownSnapshots = snapshots.stream()
                .filter(snapshot -> snapshot.getProjectId().equals(projectId)).toList();
        int firstWeek = ownSnapshots.stream().mapToInt(WeeklySnapshot::getWeek).min().orElse(week);
        WeeklySnapshot snapshot = ownSnapshots.stream().filter(s -> s.getWeek() == week).findFirst().orElseThrow();

        RiskAssessment risk = RiskScorer.assess(model, config.getWeightFactors(), indicators);
        List<Alert> alerts = alertRepository.findByProjectIdOrderByWeek(projectId).stream()
                .filter(alert -> alert.getWeek() <= week).toList();
        Map<Integer, ManualRiskRating> manualRatings = new HashMap<>();
        ownSnapshots.forEach(own -> manualRatings.put(own.getWeek(), own.getManualRiskRating()));
        List<HistoryPoint> history = ProjectDetailCalculator.history(assessments, alerts, manualRatings, week);
        WeekCalendar calendar = WeekCalendar.fromProject(project.get(), firstWeek);
        List<FactorRow> topFactors = ProjectDetailCalculator.topFactorRows(risk);
        List<Double> scores = history.stream().map(HistoryPoint::score).toList();
        AiForecast forecast = AiForecastCalculator.forecast(risk, assessment.getScore(), config,
                model.getHorizonWeeks(), scores, assessment.isTrend());
        MeasureSuggester.Overview measures = MeasureSuggester.suggest(risk, assessment.getLevel(),
                measureCatalog.entries(), measureDecisionRepository.findByProjectIdAndWeekOrderById(projectId, week));

        return Optional.of(new ProjectDetail(project.get(), week, weeks, calendar,
                WeekCalendar.projectWeek(week, firstWeek), WeekCalendar.plannedWeeks(project.get()), assessment, risk,
                ExplanationFormatter.format(risk), topFactors, ProjectDetailCalculator.factorRows(risk),
                ProjectDetailCalculator.indicatorRows(indicators), ProjectDetailCalculator.qualityFlags(snapshot),
                alerts, history, ProjectDetailCalculator.compare(snapshot.getManualRiskRating(), assessment.getLevel()),
                PortfolioCalculator.uncertaintyReason(risk), PortfolioCalculator.dataQualityReason(risk),
                ChartConfigs.scoreHistory(history, calendar, config.getYellowThreshold(), config.getRedThreshold()),
                ChartConfigs.riskPoints(topFactors), forecast, AiModelInfo.of(model), measures));
    }

    /** Gewählte Woche, sonst die letzte bewertete Woche bis dahin, sonst die erste bzw. letzte Woche. */
    static int chooseWeek(List<Integer> weeks, Integer requestedWeek) {
        if (requestedWeek == null) {
            return weeks.getLast();
        }
        return weeks.stream().filter(week -> week <= requestedWeek).reduce((first, second) -> second)
                .orElse(weeks.getFirst());
    }
}
