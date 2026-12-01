package at.technikum.wi23b097.fruehwarnsystem.domain;

/**
 * Rolle, in der eine Person eine Aktion ausführt (z. B. einen Alert bestätigt).
 * <p>
 * Umsetzung TA-10 (keine personenbezogenen Daten): Statt eines Namens wird nur die Rolle gespeichert; es gibt keine
 * Anmeldung. Umsetzung TA-06 (Rolle im Audit-Log).
 */
public enum ActorRole {

    PMO("PMO"),
    PROJECT_LEAD("Projektleitung"),
    DIVISION_LEAD("Bereichsleitung");

    private final String label;

    ActorRole(String label) {
        this.label = label;
    }

    /** Fachliche Bezeichnung für die Oberfläche. */
    public String getLabel() {
        return label;
    }
}
