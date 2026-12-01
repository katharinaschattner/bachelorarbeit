package at.technikum.wi23b097.fruehwarnsystem.data;

import java.util.Map;

/**
 * Eine Datenzeile einer CSV-Datei mit Zeilennummer (für Meldungen).
 * <p>
 * Umsetzung TA-01.
 *
 * @param line   Zeilennummer in der Datei (Kopfzeile = 1)
 * @param values Werte je Spaltenname
 */
public record CsvRow(int line, Map<String, String> values) {

    /** Liefert den Wert einer Spalte oder {@code null}, wenn die Zelle leer ist. */
    public String get(String column) {
        String value = values.get(column);
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Liefert die Spalte „week“ als ganze Zahl ≥ 1 oder {@code null}, wenn sie fehlt oder ungültig ist. */
    public Integer getWeek() {
        String raw = get("week");
        if (raw == null) {
            return null;
        }
        try {
            int week = Integer.parseInt(raw);
            return week >= 1 ? week : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
