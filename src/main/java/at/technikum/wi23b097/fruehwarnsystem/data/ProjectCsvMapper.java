package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.ValueKind;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Wandelt Zeilen der Datei {@value #FILE_NAME} in Projekte um und prüft die Stammdaten.
 * <p>
 * Umsetzung TA-01 und TA-03: Zeilen ohne Pflichtangaben (id, name, startDate, plannedEndDate, budget > 0)
 * oder mit widersprüchlichen Angaben werden verworfen und als Fehler gemeldet; Stammdaten werden nicht
 * fortgeschrieben, weil ohne sie keine Indikatoren berechnet werden können.
 */
public final class ProjectCsvMapper {

    public static final String FILE_NAME = "projects.csv";

    public static final List<String> COLUMNS = List.of(
            "id", "name", "client", "startDate", "plannedEndDate", "budget", "plannedEffortHours");

    private ProjectCsvMapper() {
    }

    public static List<Project> map(List<CsvRow> rows, ImportReport report) {
        List<Project> projects = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (CsvRow row : rows) {
            try {
                Project project = mapRow(row, report);
                if (!ids.add(project.getId())) {
                    throw new IllegalArgumentException("Projekt-ID „" + project.getId() + "“ ist doppelt");
                }
                projects.add(project);
            } catch (IllegalArgumentException | DateTimeParseException e) {
                report.addError(FILE_NAME, row.line(), "Zeile verworfen: " + e.getMessage());
            }
        }
        return projects;
    }

    private static Project mapRow(CsvRow row, ImportReport report) {
        String id = required(row, "id");
        String name = required(row, "name");
        LocalDate startDate = LocalDate.parse(required(row, "startDate"));
        LocalDate plannedEndDate = LocalDate.parse(required(row, "plannedEndDate"));
        if (plannedEndDate.isBefore(startDate)) {
            throw new IllegalArgumentException("plannedEndDate liegt vor startDate");
        }
        double budget = requiredNumber(row, "budget", ValueKind.POSITIVE);

        ParsedValue effort = ParsedValue.parse(row.get("plannedEffortHours"), ValueKind.POSITIVE);
        if (effort.problem() != null) {
            report.addWarning(FILE_NAME, row.line(), "plannedEffortHours: " + effort.problem() + " – ignoriert");
        }
        return new Project(id, name, row.get("client"), startDate, plannedEndDate, budget, effort.value());
    }

    private static String required(CsvRow row, String column) {
        String value = row.get(column);
        if (value == null) {
            throw new IllegalArgumentException("Pflichtfeld „" + column + "“ fehlt");
        }
        return value;
    }

    private static double requiredNumber(CsvRow row, String column, ValueKind kind) {
        ParsedValue parsed = ParsedValue.parse(required(row, column), kind);
        if (!parsed.isPresent()) {
            throw new IllegalArgumentException(column + ": " + parsed.problem());
        }
        return parsed.value();
    }
}
