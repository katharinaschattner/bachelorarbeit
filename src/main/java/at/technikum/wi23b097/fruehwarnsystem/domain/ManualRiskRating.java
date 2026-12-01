package at.technikum.wi23b097.fruehwarnsystem.domain;

/**
 * Manuelle Risikoeinschätzung aus dem (simulierten) Risikoregister, je Projekt und Woche.
 * <p>
 * Grundlage für den Abgleich Systembewertung vs. manuelle Einschätzung (FA-17, teilw.) und Vergleichsverfahren
 * „bisheriges Vorgehen“ bei H3. Fehlt der Eintrag einer Woche, gilt er als „nicht gepflegt“ – nie als niedrig.
 */
public enum ManualRiskRating {

    LOW("niedrig"),
    MEDIUM("mittel"),
    HIGH("hoch");

    private final String label;

    ManualRiskRating(String label) {
        this.label = label;
    }

    /** Fachliche Bezeichnung für die Oberfläche. */
    public String getLabel() {
        return label;
    }

    /** Bezeichnung einer möglicherweise fehlenden Einschätzung: „nicht gepflegt“ statt eines Werts. */
    public static String labelOf(ManualRiskRating rating) {
        return rating == null ? "nicht gepflegt" : rating.getLabel();
    }
}
