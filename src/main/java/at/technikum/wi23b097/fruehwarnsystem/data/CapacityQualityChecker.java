package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.data.MissingValueResolver.ResolvedValue;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacity;
import at.technikum.wi23b097.fruehwarnsystem.domain.ValueKind;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Datenqualitätsprüfung der Rollenkapazitäten aus {@value #FILE_NAME}.
 * <p>
 * Umsetzung TA-03, FA-21 und TA-10 (nur Rollen, keine Personen). Gleiche Regeln wie bei den Wochenständen:
 * Zeilen mit unbekannter Rolle, ungültiger oder doppelter Woche werden verworfen; je Rolle wird die Reihe
 * lückenlos aufgebaut; ungültige oder fehlende Werte (verfügbare Stunden müssen &gt; 0 sein) werden
 * fortgeschrieben oder als unbekannt geführt.
 */
public final class CapacityQualityChecker {

    public static final String FILE_NAME = "role_capacity.csv";

    public static final List<String> COLUMNS = List.of("role", "week", "availableHours");

    private CapacityQualityChecker() {
    }

    public static List<RoleCapacity> check(List<CsvRow> rows, String dataSource, Instant importedAt,
                                           ImportReport report) {
        Map<Role, Map<Integer, CsvRow>> rowsByRole = groupValidRows(rows, report);
        List<RoleCapacity> capacities = new ArrayList<>();
        rowsByRole.forEach((role, rowsByWeek) ->
                capacities.addAll(buildRole(role, rowsByWeek, dataSource, importedAt, report)));
        return capacities;
    }

    private static Map<Role, Map<Integer, CsvRow>> groupValidRows(List<CsvRow> rows, ImportReport report) {
        Map<Role, Map<Integer, CsvRow>> rowsByRole = new EnumMap<>(Role.class);
        for (CsvRow row : rows) {
            Role role = parseRole(row.get("role"));
            if (role == null) {
                report.addError(FILE_NAME, row.line(), "Zeile verworfen: unbekannte Rolle „" + row.get("role")
                        + "“ (erlaubt: DEVELOPMENT, TEST, ARCHITECTURE, OPERATIONS)");
                continue;
            }
            Integer week = row.getWeek();
            if (week == null) {
                report.addError(FILE_NAME, row.line(),
                        "Zeile verworfen: ungültige Woche „" + row.get("week") + "“ (erwartet: ganze Zahl ≥ 1)");
                continue;
            }
            Map<Integer, CsvRow> rowsByWeek = rowsByRole.computeIfAbsent(role, r -> new TreeMap<>());
            if (rowsByWeek.containsKey(week)) {
                report.addError(FILE_NAME, row.line(), "Zeile verworfen: Woche " + week + " für Rolle "
                        + role + " ist doppelt (erste Zeile wird verwendet)");
                continue;
            }
            rowsByWeek.put(week, row);
        }
        return rowsByRole;
    }

    private static List<RoleCapacity> buildRole(Role role, Map<Integer, CsvRow> rowsByWeek, String dataSource,
                                                Instant importedAt, ImportReport report) {
        int firstWeek = rowsByWeek.keySet().stream().min(Integer::compare).orElseThrow();
        int lastWeek = rowsByWeek.keySet().stream().max(Integer::compare).orElseThrow();

        List<ParsedValue> series = new ArrayList<>();
        for (int week = firstWeek; week <= lastWeek; week++) {
            CsvRow row = rowsByWeek.get(week);
            if (row == null) {
                report.addWarning(FILE_NAME, 0, "Rolle " + role + ": Wochenzeile " + week
                        + " fehlt – Wert wird als fehlend behandelt");
                series.add(ParsedValue.missing("Wochenzeile fehlt im Import"));
            } else {
                series.add(ParsedValue.parse(row.get("availableHours"), ValueKind.POSITIVE));
            }
        }

        List<ResolvedValue> resolved = MissingValueResolver.resolve(series, firstWeek);
        List<RoleCapacity> capacities = new ArrayList<>();
        for (int i = 0; i < resolved.size(); i++) {
            ResolvedValue value = resolved.get(i);
            if (value.issue() != null) {
                report.countValueIssue(value.issue());
            }
            capacities.add(new RoleCapacity(role, firstWeek + i, value.value(), value.issue(), value.message(),
                    dataSource, importedAt));
        }
        return capacities;
    }

    private static Role parseRole(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Role.valueOf(raw.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
