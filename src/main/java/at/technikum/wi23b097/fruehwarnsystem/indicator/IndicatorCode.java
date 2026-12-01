package at.technikum.wi23b097.fruehwarnsystem.indicator;

/**
 * Frühindikatoren laut Konzept Abschnitt 4 mit fachlicher Bezeichnung, Dimension und Risikorichtung.
 * <p>
 * Umsetzung FA-02 (Indikatoren aus Termin, Kosten/Aufwand, Qualität, Ressourcen) und FA-10 (fachliche
 * Bezeichnungen). Für die Modellbewertung werden alle Indikatoren so orientiert, dass höhere Werte ein höheres
 * Risiko bedeuten ({@link #toRisk(double)}): SPI und CPI gehen als 1 − SPI bzw. 1 − CPI ein, SPI_TREND mit
 * umgekehrtem Vorzeichen (fallende Terminleistung = Risiko).
 */
public enum IndicatorCode {

    SPI("Terminleistung", "Terminverzug", Dimension.SCHEDULE),
    SPI_TREND("Terminentwicklung", "Terminleistung fällt", Dimension.SCHEDULE),
    CPI("Kostenleistung", "Kostenüberschreitung", Dimension.COST),
    BURN("Budgetverbrauch vs. Fortschritt", "Budget schneller verbraucht als Fortschritt", Dimension.COST),
    DEFECT_BACKLOG("Fehlerrückstau", "offene Fehler steigen", Dimension.QUALITY),
    DEFECT_NET("Fehler-Nettozugang", "mehr neue als behobene Fehler", Dimension.QUALITY),
    SCOPE_CHANGE("Änderungsdruck", "viele Änderungsanforderungen", Dimension.SCOPE),
    ROLE_LOAD("Ressourcenengpass", "gemeinsam genutzte Rolle überlastet", Dimension.RESOURCES);

    /** Dimension des Indikators. */
    public enum Dimension {
        SCHEDULE("Termin"), COST("Kosten"), QUALITY("Qualität"), SCOPE("Umfang"), RESOURCES("Ressourcen");

        private final String label;

        Dimension(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private final String name;
    private final String riskLabel;
    private final Dimension dimension;

    IndicatorCode(String name, String riskLabel, Dimension dimension) {
        this.name = name;
        this.riskLabel = riskLabel;
        this.dimension = dimension;
    }

    /** Fachliche Bezeichnung des Indikators, z. B. „Terminleistung“. */
    public String getName() {
        return name;
    }

    /** Fachliche Beschreibung des Risikos, z. B. „Terminverzug“ (für Erklärungen). */
    public String getRiskLabel() {
        return riskLabel;
    }

    public Dimension getDimension() {
        return dimension;
    }

    /** Orientiert einen Rohwert so, dass höhere Werte ein höheres Risiko bedeuten (Konzept Abschnitt 4). */
    public double toRisk(double rawValue) {
        return switch (this) {
            case SPI, CPI -> 1 - rawValue;
            case SPI_TREND -> -rawValue;
            default -> rawValue;
        };
    }
}
