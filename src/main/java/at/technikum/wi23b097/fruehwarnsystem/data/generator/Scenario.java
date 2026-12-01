package at.technikum.wi23b097.fruehwarnsystem.data.generator;

/**
 * Szenario, nach dem sich ein synthetisches Projekt entwickelt (Konzept Abschnitt 7).
 * <p>
 * Umsetzung TA-11 (Evaluationsszenarien). RESOURCE_BOTTLENECK wird nicht je Projekt gezogen, sondern
 * ergibt sich aus einem Kapazitätseinbruch im Rollenpool.
 */
public enum Scenario {

    NORMAL("unauffällig"),
    SCHEDULE_DRIFT("schleichender Terminverzug"),
    COST_OVERRUN("Kostenüberschreitung"),
    QUALITY_ISSUE("Qualitätsproblem"),
    SCOPE_CREEP("Umfangsausweitung"),
    RESOURCE_BOTTLENECK("Ressourcenengpass");

    private final String label;

    Scenario(String label) {
        this.label = label;
    }

    /** Fachliche Bezeichnung für die Oberfläche. */
    public String getLabel() {
        return label;
    }
}
