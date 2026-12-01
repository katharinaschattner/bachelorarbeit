package at.technikum.wi23b097.fruehwarnsystem.domain;

/**
 * Wertebereich eines Messwerts; Grundlage der Gültigkeitsprüfung beim Import.
 * <p>
 * Umsetzung TA-03: Werte außerhalb des Bereichs gelten als ungültig und werden wie fehlende Werte behandelt.
 */
public enum ValueKind {

    /** Anteil zwischen 0 und 1 (z. B. Fertigstellungsgrad). */
    SHARE,
    /** Nicht-negativer Betrag (z. B. Kosten, Stunden). */
    AMOUNT,
    /** Nicht-negative ganze Zahl (z. B. Anzahl Tickets). */
    COUNT,
    /** Echt positiver Betrag (z. B. verfügbare Stunden, Divisor in Indikatoren). */
    POSITIVE;

    /** Prüft, ob der Wert im zulässigen Bereich liegt. */
    public boolean isValid(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return false;
        }
        return switch (this) {
            case SHARE -> value >= 0 && value <= 1;
            case AMOUNT -> value >= 0;
            case COUNT -> value >= 0 && value == Math.rint(value);
            case POSITIVE -> value > 0;
        };
    }

    /** Beschreibung des zulässigen Bereichs für Meldungen. */
    public String describeRange() {
        return switch (this) {
            case SHARE -> "zwischen 0 und 1";
            case AMOUNT -> "größer oder gleich 0";
            case COUNT -> "ganze Zahl größer oder gleich 0";
            case POSITIVE -> "größer als 0";
        };
    }
}
