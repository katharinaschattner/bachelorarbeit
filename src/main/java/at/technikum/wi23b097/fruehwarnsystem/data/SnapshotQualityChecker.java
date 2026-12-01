package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.data.MissingValueResolver.ResolvedValue;
import at.technikum.wi23b097.fruehwarnsystem.domain.DataQualityFlag;
import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Datenqualitätsprüfung der Wochenstände aus {@value #FILE_NAME} und Aufbau der {@link WeeklySnapshot}s.
 * <p>
 * Umsetzung TA-03 und FA-21. Ablauf je Projekt:
 * <ol>
 *     <li>Zeilen ohne bekanntes Projekt, ohne gültige Woche oder doppelte Wochen werden gemeldet und verworfen.</li>
 *     <li>Die Wochen werden lückenlos von der ersten bis zur letzten gelieferten Woche aufgebaut; eine
 *     fehlende Wochenzeile zählt als „alle Werte fehlen“.</li>
 *     <li>Jeder Messwert wird auf Gültigkeit geprüft (Zahl, Wertebereich); ungültige Werte gelten als fehlend.</li>
 *     <li>Plausibilität: Kumulierte Größen (Kosten, Fertigstellungsgrad) dürfen nicht sinken. Ein Wert, der
 *     kleiner ist als der zuvor gelieferte gültige Wert, wird als unplausibel verworfen. Verglichen wird mit dem
 *     zuletzt gelieferten Wert, auch wenn dieser selbst verworfen wurde: So fällt ein einzelner Ausreißer weg,
 *     eine dauerhafte Korrektur nach unten wird aber nur in der ersten Woche verworfen.</li>
 *     <li>Fehlende und verworfene Werte werden über {@link MissingValueResolver} fortgeschrieben („ersetzt“) oder
 *     als unbekannt geführt; der Hinweis nennt den Grund und den ursprünglichen Wert.</li>
 *     <li>Optional: Eintrag im Risikoregister je Woche (FA-17); leer = nicht gepflegt, wird nicht fortgeschrieben.</li>
 * </ol>
 */
public final class SnapshotQualityChecker {

    public static final String FILE_NAME = "snapshots.csv";

    /** Pflichtspalten: Schlüssel und alle Messwerte. */
    public static final List<String> REQUIRED_COLUMNS = Stream.concat(
            Stream.of("projectId", "week"),
            Arrays.stream(SnapshotField.values()).map(SnapshotField::getColumn)).toList();

    /** Optionale Spalte: Eintrag im Risikoregister (LOW, MEDIUM, HIGH; leer = nicht gepflegt). */
    public static final String MANUAL_RISK_RATING = "manualRiskRating";

    /** Alle Spalten in Exportreihenfolge. */
    public static final List<String> COLUMNS = Stream.concat(REQUIRED_COLUMNS.stream(),
            Stream.of(MANUAL_RISK_RATING)).toList();

    /** Kumulierte Größen, die von Woche zu Woche nicht sinken dürfen. */
    private static final List<SnapshotField> CUMULATIVE_FIELDS =
            List.of(SnapshotField.ACTUAL_PROGRESS, SnapshotField.ACTUAL_COST);

    private SnapshotQualityChecker() {
    }

    public static List<WeeklySnapshot> check(List<CsvRow> rows, Set<String> projectIds, String dataSource,
                                             Instant importedAt, ImportReport report) {
        Map<String, Map<Integer, CsvRow>> rowsByProject = groupValidRows(rows, projectIds, report);
        List<WeeklySnapshot> snapshots = new ArrayList<>();
        rowsByProject.forEach((projectId, rowsByWeek) ->
                snapshots.addAll(buildProject(projectId, rowsByWeek, dataSource, importedAt, report)));
        return snapshots;
    }

    private static Map<String, Map<Integer, CsvRow>> groupValidRows(List<CsvRow> rows, Set<String> projectIds,
                                                                    ImportReport report) {
        Map<String, Map<Integer, CsvRow>> rowsByProject = new TreeMap<>();
        for (CsvRow row : rows) {
            String projectId = row.get("projectId");
            if (projectId == null || !projectIds.contains(projectId)) {
                report.addError(FILE_NAME, row.line(), "Zeile verworfen: unbekanntes Projekt „" + projectId + "“");
                continue;
            }
            Integer week = row.getWeek();
            if (week == null) {
                report.addError(FILE_NAME, row.line(),
                        "Zeile verworfen: ungültige Woche „" + row.get("week") + "“ (erwartet: ganze Zahl ≥ 1)");
                continue;
            }
            Map<Integer, CsvRow> rowsByWeek = rowsByProject.computeIfAbsent(projectId, id -> new TreeMap<>());
            if (rowsByWeek.containsKey(week)) {
                report.addError(FILE_NAME, row.line(), "Zeile verworfen: Woche " + week + " für Projekt "
                        + projectId + " ist doppelt (erste Zeile wird verwendet)");
                continue;
            }
            rowsByWeek.put(week, row);
        }
        return rowsByProject;
    }

    private static List<WeeklySnapshot> buildProject(String projectId, Map<Integer, CsvRow> rowsByWeek,
                                                     String dataSource, Instant importedAt, ImportReport report) {
        int firstWeek = rowsByWeek.keySet().stream().min(Integer::compare).orElseThrow();
        int lastWeek = rowsByWeek.keySet().stream().max(Integer::compare).orElseThrow();

        List<WeeklySnapshot> snapshots = new ArrayList<>();
        for (int week = firstWeek; week <= lastWeek; week++) {
            snapshots.add(new WeeklySnapshot(projectId, week, dataSource, importedAt));
            if (!rowsByWeek.containsKey(week)) {
                report.addWarning(FILE_NAME, 0, "Projekt " + projectId + ": Wochenzeile " + week
                        + " fehlt – Werte werden als fehlend behandelt");
            }
        }

        for (SnapshotField field : SnapshotField.values()) {
            List<ParsedValue> series = parseSeries(field, rowsByWeek, firstWeek, lastWeek, report);
            List<ResolvedValue> resolved = MissingValueResolver.resolve(series, firstWeek);
            for (int i = 0; i < snapshots.size(); i++) {
                WeeklySnapshot snapshot = snapshots.get(i);
                ResolvedValue value = resolved.get(i);
                snapshot.setValue(field, value.value());
                if (value.issue() != null) {
                    addFlag(snapshot, new DataQualityFlag(field, value.issue(), value.message()), report);
                }
            }
        }

        for (WeeklySnapshot snapshot : snapshots) {
            CsvRow row = rowsByWeek.get(snapshot.getWeek());
            snapshot.setManualRiskRating(row == null ? null : parseRating(row, report));
        }
        return snapshots;
    }

    /**
     * Eintrag im Risikoregister (FA-17). Leer = nicht gepflegt; ein unbekannter Wert wird gemeldet und ebenfalls als
     * nicht gepflegt behandelt. Er wird nicht fortgeschrieben, da er kein Messwert ist.
     */
    private static ManualRiskRating parseRating(CsvRow row, ImportReport report) {
        String raw = row.get(MANUAL_RISK_RATING);
        if (raw == null) {
            return null;
        }
        try {
            return ManualRiskRating.valueOf(raw.toUpperCase());
        } catch (IllegalArgumentException e) {
            report.addWarning(FILE_NAME, row.line(), MANUAL_RISK_RATING + " „" + raw
                    + "“ unbekannt (erlaubt: LOW, MEDIUM, HIGH) – als nicht gepflegt behandelt");
            return null;
        }
    }

    /** Liest die Wochenreihe eines Felds ein und verwirft ungültige sowie unplausible Werte (mit Grund). */
    private static List<ParsedValue> parseSeries(SnapshotField field, Map<Integer, CsvRow> rowsByWeek,
                                                 int firstWeek, int lastWeek, ImportReport report) {
        boolean cumulative = CUMULATIVE_FIELDS.contains(field);
        List<ParsedValue> series = new ArrayList<>();
        Double previousValue = null;
        String previousRaw = null;
        int previousWeek = 0;
        for (int week = firstWeek; week <= lastWeek; week++) {
            CsvRow row = rowsByWeek.get(week);
            if (row == null) {
                series.add(ParsedValue.missing("Wochenzeile fehlt im Import"));
                continue;
            }
            String raw = row.get(field.getColumn());
            ParsedValue parsed = ParsedValue.parse(raw, field.getKind());
            if (cumulative && parsed.isPresent()) {
                double value = parsed.value();
                if (previousValue != null && value < previousValue) {
                    report.countImplausible();
                    parsed = ParsedValue.missing("unplausibler Wert „" + raw + "“ verworfen (kleiner als „"
                            + previousRaw + "“ in Woche " + previousWeek + ", obwohl die Größe kumuliert ist)");
                }
                previousValue = value;
                previousRaw = raw;
                previousWeek = week;
            }
            series.add(parsed);
        }
        return series;
    }

    private static void addFlag(WeeklySnapshot snapshot, DataQualityFlag flag, ImportReport report) {
        snapshot.addQualityFlag(flag);
        report.countValueIssue(flag.getType());
    }
}
