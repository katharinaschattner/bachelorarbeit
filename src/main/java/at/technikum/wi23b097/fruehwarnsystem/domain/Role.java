package at.technikum.wi23b097.fruehwarnsystem.domain;

/**
 * Rolle im gemeinsam genutzten Ressourcenpool.
 * <p>
 * Umsetzung TA-10: Ressourcen werden ausschließlich auf Ebene von Rollen geführt, nie als einzelne Personen.
 */
public enum Role {

    DEVELOPMENT("Entwicklung"),
    TEST("Test"),
    ARCHITECTURE("Architektur"),
    OPERATIONS("Betrieb");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    /** Fachliche Bezeichnung für die Oberfläche. */
    public String getLabel() {
        return label;
    }
}
