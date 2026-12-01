package at.technikum.wi23b097.fruehwarnsystem.indicator;

/**
 * Datenqualitätsstatus eines Indikatorwerts.
 * <p>
 * Umsetzung TA-03 und FA-21: Der Status ergibt sich aus den Datenqualitätsmarkierungen der verwendeten
 * Eingangswerte. Vorrang: unbekannt vor zu wenig Historie vor ersetzt vor ok.
 */
public enum IndicatorStatus {

    /** Alle Eingangswerte sind Originalwerte. */
    OK("ok"),
    /** Mindestens ein Eingangswert wurde fortgeschrieben bzw. ersatzweise bestimmt; der Wert ist berechnet. */
    REPLACED("beruht auf ersetzten Werten"),
    /**
     * Am Projektanfang noch nicht berechenbar (z. B. Terminentwicklung in der ersten Woche); kein Wert.
     * Das ist keine Datenlücke und löst keine Datenqualitätswarnung aus.
     */
    INSUFFICIENT_HISTORY("zu wenig Historie"),
    /** Mindestens ein benötigter Eingangswert ist unbekannt oder der Indikator ist nicht definiert; kein Wert. */
    UNKNOWN("unbekannt");

    private final String label;

    IndicatorStatus(String label) {
        this.label = label;
    }

    /** Fachliche Bezeichnung für die Oberfläche. */
    public String getLabel() {
        return label;
    }
}
