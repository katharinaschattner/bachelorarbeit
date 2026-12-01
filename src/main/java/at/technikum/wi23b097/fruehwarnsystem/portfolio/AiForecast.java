package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;

import java.util.List;

/**
 * KI-Prognose eines Projekts in einer Woche: Prognosestufe aus dem Risikowert des gelernten Modells, die stärksten
 * risikoerhöhenden Treiber und gegebenenfalls eine einfache Trendfortschreibung.
 * <p>
 * Umsetzung TA-04 und FA-10 (KI-Bewertung erkennbar und erklärt) sowie FA-05 (Fortschreibung des Trends). Die
 * Prognose wird aus der gespeicherten Bewertung abgeleitet und ändert weder Risikowert noch Warnstufe oder Alerts.
 * Der Risikowert ist wegen der ausgeglichenen Klassengewichte keine kalibrierte Wahrscheinlichkeit; deshalb wird nur
 * eine Stufe angezeigt, keine Prozentangabe. Die Trendfortschreibung ist eine lineare Rechnung, keine KI.
 *
 * @param level        Prognosestufe (Grenzen = Gelb- und Rot-Schwelle der Konfiguration)
 * @param horizonWeeks Prognosehorizont des Modells in Wochen
 * @param drivers      höchstens {@value AiForecastCalculator#MAX_DRIVERS} risikoerhöhende Treiber, stärkster zuerst
 * @param weeksToRed   Trendfortschreibung: Wochen bis zur Rot-Schwelle oder {@code null} (kein Trend-Kennzeichen,
 *                     schon Rot oder mehr als {@value AiForecastCalculator#MAX_PROJECTION_WEEKS} Wochen)
 */
public record AiForecast(ForecastLevel level, int horizonWeeks, List<Driver> drivers, Integer weeksToRed) {

    /** Prognosestufe: Risiko, im Prognosehorizont kritisch zu werden. */
    public enum ForecastLevel {
        LOW("geringes Risiko"), ELEVATED("erhöhtes Risiko"), HIGH("hohes Risiko");

        private final String label;

        ForecastLevel(String label) {
            this.label = label;
        }

        /** Kurzbezeichnung, z. B. „hohes Risiko“. */
        public String getLabel() {
            return label;
        }

        /** Ganzer Satz, z. B. „Hohes Risiko, in den nächsten 4 Wochen kritisch zu werden“. */
        public String sentence(int horizonWeeks) {
            return Character.toUpperCase(label.charAt(0)) + label.substring(1) + ", in den nächsten " + horizonWeeks
                    + " Wochen kritisch zu werden";
        }

        /** Gleiche Grenzen wie die Warnstufen: unter Gelb gering, ab Gelb erhöht, ab Rot hoch. */
        public static ForecastLevel of(WarningLevel level) {
            return switch (level) {
                case GREEN -> LOW;
                case YELLOW -> ELEVATED;
                case RED -> HIGH;
            };
        }
    }

    /**
     * Ein risikoerhöhender Treiber aus der Erklärung.
     *
     * @param label  fachliche Risikobezeichnung, z. B. „Kostenüberschreitung“
     * @param points Risikopunkte (positiv)
     */
    public record Driver(String label, double points) {
    }

    /** Satz der Prognosestufe mit dem Horizont des Modells. */
    public String sentence() {
        return level.sentence(horizonWeeks);
    }
}
