package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.data.CapacityQualityChecker;
import at.technikum.wi23b097.fruehwarnsystem.data.ProjectCsvMapper;
import at.technikum.wi23b097.fruehwarnsystem.data.SnapshotQualityChecker;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratedDataset.CapacityValue;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratedDataset.GeneratedProject;
import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Überführt einen generierten Datensatz in die Tabellen des CSV-Importformats sowie in die
 * Grundwahrheit {@value #SCENARIOS_FILE}.
 * <p>
 * Umsetzung TA-01 (direkt importierbar) und TA-11.
 */
final class DatasetExporter {

    static final String SCENARIOS_FILE = "scenarios.csv";

    static final List<String> SCENARIO_COLUMNS = List.of(
            "projectId", "scenario", "triggerWeek", "criticalWeek", "bottleneckRole", "bottleneckWeek");

    private DatasetExporter() {
    }

    static CsvTable projects(GeneratedDataset dataset) {
        CsvTable table = new CsvTable(ProjectCsvMapper.FILE_NAME, ProjectCsvMapper.COLUMNS);
        for (GeneratedProject generated : dataset.projects()) {
            Project p = generated.project();
            table.add(p.getId(), p.getName(), p.getClient(), p.getStartDate(), p.getPlannedEndDate(),
                    number(p.getBudget()), number(p.getPlannedEffortHours()));
        }
        return table;
    }

    /** Wochenstände bis zur letzten exportierten Woche (inkl. Risikoregister), sortiert nach Projekt und Woche. */
    static CsvTable snapshots(GeneratedDataset dataset) {
        CsvTable table = new CsvTable(SnapshotQualityChecker.FILE_NAME, SnapshotQualityChecker.COLUMNS);
        for (GeneratedProject generated : dataset.projects()) {
            List<WeekValues> weeks = generated.weeksUntil(dataset.lastWeek());
            for (int i = 0; i < weeks.size(); i++) {
                WeekValues week = weeks.get(i);
                List<Object> row = new ArrayList<>(List.of(generated.project().getId(), week.week()));
                for (SnapshotField field : SnapshotField.values()) {
                    row.add(number(value(week, field)));
                }
                ManualRiskRating rating = generated.manualRatings().get(i);
                row.add(rating == null ? "" : rating.name());
                table.add(row.toArray());
            }
        }
        return table;
    }

    static CsvTable capacities(GeneratedDataset dataset) {
        CsvTable table = new CsvTable(CapacityQualityChecker.FILE_NAME, CapacityQualityChecker.COLUMNS);
        for (CapacityValue capacity : dataset.capacities()) {
            table.add(capacity.role().name(), capacity.week(), number(capacity.availableHours()));
        }
        return table;
    }

    static CsvTable scenarios(GeneratedDataset dataset) {
        CsvTable table = new CsvTable(SCENARIOS_FILE, SCENARIO_COLUMNS);
        for (GeneratedProject generated : dataset.projects()) {
            Role role = generated.bottleneckRole();
            table.add(generated.project().getId(), generated.scenario().name(), generated.triggerWeek(),
                    generated.criticalWeek(), role == null ? null : role.name(), generated.bottleneckWeek());
        }
        return table;
    }

    static double value(WeekValues week, SnapshotField field) {
        return switch (field) {
            case PLANNED_PROGRESS -> week.plannedProgress();
            case ACTUAL_PROGRESS -> week.actualProgress();
            case ACTUAL_COST -> week.actualCost();
            case OPEN_DEFECTS -> week.openDefects();
            case NEW_DEFECTS -> week.newDefects();
            case CLOSED_DEFECTS -> week.closedDefects();
            case CHANGE_REQUESTS -> week.changeRequests();
            case DEMAND_DEVELOPMENT, DEMAND_TEST, DEMAND_ARCHITECTURE, DEMAND_OPERATIONS ->
                    week.roleDemand().get(field.getRole());
        };
    }

    /** Zahl ohne Exponentialdarstellung und ohne überflüssige Nachkommastellen (Dezimalpunkt). */
    static String number(Double value) {
        if (value == null) {
            return null;
        }
        BigDecimal decimal = BigDecimal.valueOf(value).stripTrailingZeros();
        return decimal.scale() < 0 ? decimal.setScale(0).toPlainString() : decimal.toPlainString();
    }
}
