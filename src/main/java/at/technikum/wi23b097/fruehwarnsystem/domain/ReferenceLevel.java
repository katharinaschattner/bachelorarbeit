package at.technikum.wi23b097.fruehwarnsystem.domain;

/**
 * Ergebnis des regelbasierten Ampel-Referenzverfahrens (Konzept Abschnitt 8).
 * <p>
 * Umsetzung TA-11 (Vergleich mit dem Referenzverfahren) und TA-03: Fehlt ein benötigter Wert, gibt auch das
 * Referenzverfahren nicht „Grün“ aus, sondern „nicht bewertbar“.
 */
public enum ReferenceLevel {

    GREEN("Grün"),
    YELLOW("Gelb"),
    RED("Rot"),
    NOT_ASSESSABLE("nicht bewertbar");

    private final String label;

    ReferenceLevel(String label) {
        this.label = label;
    }

    /** Fachliche Bezeichnung für die Oberfläche. */
    public String getLabel() {
        return label;
    }
}
