package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.RoleLoadTable;
import at.technikum.wi23b097.fruehwarnsystem.indicator.RoleLoadTable.RoleLoad;
import at.technikum.wi23b097.fruehwarnsystem.scoring.FactorContribution;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskAssessment;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Rein rechnende Logik der Portfolio-Übersicht (ohne Oberfläche und Datenbank, daher unit-testbar).
 * <p>
 * Umsetzung FA-12, FA-14 (teilw.), FA-10 (Haupttreiber) und TA-03 (Gründe für Unsicherheit und
 * Datenqualitätswarnung).
 */
public final class PortfolioCalculator {

    private PortfolioCalculator() {
    }

    /**
     * Zeilen für eine Woche, nach Risikowert absteigend sortiert. Es erscheinen die Projekte, die in dieser Woche
     * bewertet wurden (also laufen).
     *
     * @param indicators   Indikatoren der Projekte in dieser Woche (Schlüssel Projekt-ID)
     * @param firstWeeks   erste Datenwoche je Projekt
     * @param alerts       alle Alerts; gezählt werden offene Alerts bis einschließlich dieser Woche
     */
    public static List<ProjectRow> rows(int week, Collection<Project> projects, Map<String, Assessment> assessments,
                                        Map<String, IndicatorSet> indicators, Map<String, Integer> firstWeeks,
                                        ModelVersion model, ConfigVersion config, Collection<Alert> alerts) {
        Map<String, Long> openAlerts = alerts.stream()
                .filter(alert -> alert.getStatus() == Alert.Status.OPEN && alert.getWeek() <= week)
                .collect(Collectors.groupingBy(Alert::getProjectId, Collectors.counting()));
        List<ProjectRow> rows = new ArrayList<>();
        for (Project project : projects) {
            Assessment assessment = assessments.get(project.getId());
            IndicatorSet set = indicators.get(project.getId());
            if (assessment == null || set == null) {
                continue;
            }
            RiskAssessment risk = RiskScorer.assess(model, config.getWeightFactors(), set);
            Optional<FactorContribution> driver = mainDriver(risk);
            rows.add(new ProjectRow(project.getId(), project.getName(), project.getClient(), assessment.getLevel(),
                    assessment.getScore(), assessment.isTrend(),
                    driver.map(factor -> factor.code().getRiskLabel()).orElse(null),
                    driver.map(FactorContribution::riskPoints).orElse(null),
                    openAlerts.getOrDefault(project.getId(), 0L).intValue(),
                    WeekCalendar.projectWeek(week, firstWeeks.get(project.getId())),
                    WeekCalendar.plannedWeeks(project), assessment.isUncertain(), uncertaintyReason(risk),
                    assessment.isDataQualityWarning(), dataQualityReason(risk), assessment.getReferenceLevel()));
        }
        rows.sort(Comparator.comparingDouble(ProjectRow::score).reversed().thenComparing(ProjectRow::projectId));
        return rows;
    }

    /** Größter risikoerhöhender Faktor (positiver Beitrag), sonst leer. */
    public static Optional<FactorContribution> mainDriver(RiskAssessment risk) {
        return risk.topFactors(1).stream()
                .filter(factor -> factor.direction() == FactorContribution.Direction.INCREASES)
                .findFirst();
    }

    /** „Nicht bewertbar: Terminentwicklung (zu wenig Historie); …“ oder {@code null}. */
    public static String uncertaintyReason(RiskAssessment risk) {
        List<FactorContribution> notAssessable = risk.notAssessable();
        if (notAssessable.isEmpty()) {
            return null;
        }
        return "Nicht bewertbar: " + notAssessable.stream()
                .map(factor -> factor.code().getName() + " (" + factor.indicator().status().getLabel() + ")")
                .collect(Collectors.joining("; "));
    }

    /** Hinweise der wegen Datenlücken unbekannten Indikatoren oder {@code null}. */
    public static String dataQualityReason(RiskAssessment risk) {
        List<String> reasons = risk.contributions().stream()
                .filter(factor -> factor.indicator().isUnknown())
                .map(factor -> factor.code().getName() + ": " + String.join(", ", factor.indicator().notes()))
                .toList();
        return reasons.isEmpty() ? null : "Datenlücke – " + String.join("; ", reasons);
    }

    /** Auslastung jeder Rolle in einer Woche mit den Projekten, die die Rolle benötigen. */
    public static List<RoleLoadRow> roleLoads(int week, RoleLoadTable table, Collection<String> projectIds) {
        List<RoleLoadRow> rows = new ArrayList<>();
        for (Role role : Role.values()) {
            RoleLoad load = table.get(role, week);
            List<String> users = projectIds.stream().filter(id -> usesRole(table, id, role, week)).sorted().toList();
            boolean overloaded = load.load() != null && load.load() > 1.0;
            rows.add(new RoleLoadRow(role, load.load(), load.demand(), load.capacity(), overloaded, users,
                    load.status(), load.notes()));
        }
        return rows;
    }

    /** Ist der Bedarf in dieser Woche noch unbekannt, zählt das Projekt wie bei ROLE_LOAD als Nutzer der Rolle. */
    private static boolean usesRole(RoleLoadTable table, String projectId, Role role, int week) {
        Double hours = table.demand(projectId, role, week).hours();
        return hours == null || hours > 0;
    }

    /** Anzahl Projekte je Warnstufe (alle Stufen, auch mit 0). */
    public static Map<WarningLevel, Long> countByLevel(List<ProjectRow> rows) {
        Map<WarningLevel, Long> counts = new EnumMap<>(WarningLevel.class);
        for (WarningLevel level : WarningLevel.values()) {
            counts.put(level, rows.stream().filter(row -> row.level() == level).count());
        }
        return counts;
    }
}
