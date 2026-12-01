package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.ValueKind;

/**
 * Ergebnis des Einlesens eines einzelnen Messwerts.
 * <p>
 * Umsetzung TA-03: Ungültige Werte werden verworfen ({@code value == null}) und der Grund festgehalten,
 * damit sie anschließend wie fehlende Werte behandelt und gekennzeichnet werden können.
 *
 * @param value   gültiger Wert oder {@code null} (fehlt bzw. ungültig)
 * @param problem Grund, warum der Wert fehlt; {@code null} bei gültigem Wert oder leerer Zelle
 */
public record ParsedValue(Double value, String problem) {

    /** Leere Zelle. */
    public static ParsedValue missing() {
        return new ParsedValue(null, null);
    }

    /** Wert fehlt aus einem bestimmten Grund (z. B. ganze Wochenzeile fehlt). */
    public static ParsedValue missing(String problem) {
        return new ParsedValue(null, problem);
    }

    /** Wandelt den Zellinhalt in eine Zahl um und prüft den Wertebereich. */
    public static ParsedValue parse(String raw, ValueKind kind) {
        if (raw == null || raw.isBlank()) {
            return missing();
        }
        double number;
        try {
            number = Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return missing("ungültiger Wert „" + raw.trim() + "“ (keine Zahl)");
        }
        if (!kind.isValid(number)) {
            return missing("ungültiger Wert „" + raw.trim() + "“ (erwartet: " + kind.describeRange() + ")");
        }
        return new ParsedValue(number, null);
    }

    public boolean isPresent() {
        return value != null;
    }
}
