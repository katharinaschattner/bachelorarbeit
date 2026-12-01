package at.technikum.wi23b097.fruehwarnsystem.domain;

/**
 * Art eines Datenqualitätsbefunds zu einem einzelnen Wert.
 * <p>
 * Umsetzung TA-03 und FA-21: Fehlende oder ungültige Werte werden nie stillschweigend als
 * „unauffällig“ behandelt, sondern als ersetzt bzw. unbekannt gekennzeichnet. Ungültige und unplausible
 * Werte werden verworfen und genauso behandelt; der Grund steht im Hinweis des Befunds.
 */
public enum QualityIssueType {

    /** Wert fehlte, war ungültig oder unplausibel und wurde mit dem letzten bekannten Wert fortgeschrieben. */
    REPLACED("ersetzt"),
    /** Wert fehlt länger als erlaubt oder es gibt keinen Vorwert; der Wert ist unbekannt. */
    UNKNOWN("unbekannt");

    private final String label;

    QualityIssueType(String label) {
        this.label = label;
    }

    /** Fachliche Bezeichnung für die Oberfläche. */
    public String getLabel() {
        return label;
    }
}
