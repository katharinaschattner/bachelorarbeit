package at.technikum.wi23b097.fruehwarnsystem.domain;

/**
 * Warnstufe einer Bewertung (Konzept Abschnitt 6). Die Reihenfolge entspricht der Schwere.
 * <p>
 * Umsetzung FA-03 (mindestens drei Warnstufen über konfigurierbare Schwellen).
 */
public enum WarningLevel {

    GREEN("Grün – unauffällig"),
    YELLOW("Gelb – beobachten"),
    RED("Rot – Warnung");

    private final String label;

    WarningLevel(String label) {
        this.label = label;
    }

    /** Fachliche Bezeichnung für die Oberfläche. */
    public String getLabel() {
        return label;
    }

    /** {@code true}, wenn diese Stufe schwerer ist als die andere; {@code null} („keine Bewertung“) ist am leichtesten. */
    public boolean isHigherThan(WarningLevel other) {
        return other == null || ordinal() > other.ordinal();
    }
}
