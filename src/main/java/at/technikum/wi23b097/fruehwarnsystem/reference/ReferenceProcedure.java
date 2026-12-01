package at.technikum.wi23b097.fruehwarnsystem.reference;

import at.technikum.wi23b097.fruehwarnsystem.domain.ReferenceLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;

/**
 * Regelbasiertes Ampel-Referenzverfahren (Konzept Abschnitt 8), simuliert das übliche Vorgehen ohne Gewichte,
 * Trend und projektübergreifende Indikatoren.
 * <p>
 * Umsetzung TA-11 (Vergleichsverfahren für H1, H3, H4) und TA-03:
 * <ul>
 *     <li>Rot, wenn SPI &lt; 0,85 oder CPI &lt; 0,85 oder DEFECT_BACKLOG &gt; 1,8;</li>
 *     <li>Gelb, wenn SPI &lt; 0,95 oder CPI &lt; 0,95 oder DEFECT_BACKLOG &gt; 1,3;</li>
 *     <li>sonst Grün.</li>
 *     <li>Löst ein bekannter Rohwert bereits Rot aus, ist das Ergebnis Rot, auch wenn ein anderer unbekannt ist.</li>
 *     <li>Sonst gilt: Ist einer der drei Rohwerte unbekannt, ist das Ergebnis „nicht bewertbar“ – nie „Grün“
 *     (der unbekannte Wert könnte Gelb oder Rot auslösen).</li>
 * </ul>
 */
public final class ReferenceProcedure {

    /** Schwellen des Referenzverfahrens (Konzept Abschnitt 8). */
    public record Thresholds(double redSpi, double redCpi, double redDefectBacklog, double yellowSpi, double yellowCpi,
                             double yellowDefectBacklog) {

        public static final Thresholds DEFAULT = new Thresholds(0.85, 0.85, 1.8, 0.95, 0.95, 1.3);
    }

    private ReferenceProcedure() {
    }

    public static ReferenceLevel classify(IndicatorSet indicators) {
        return classify(indicators, Thresholds.DEFAULT);
    }

    public static ReferenceLevel classify(IndicatorSet indicators, Thresholds thresholds) {
        Double spi = indicators.get(IndicatorCode.SPI).value();
        Double cpi = indicators.get(IndicatorCode.CPI).value();
        Double backlog = indicators.get(IndicatorCode.DEFECT_BACKLOG).value();
        if ((spi != null && spi < thresholds.redSpi()) || (cpi != null && cpi < thresholds.redCpi())
                || (backlog != null && backlog > thresholds.redDefectBacklog())) {
            return ReferenceLevel.RED;
        }
        if (spi == null || cpi == null || backlog == null) {
            return ReferenceLevel.NOT_ASSESSABLE;
        }
        if (spi < thresholds.yellowSpi() || cpi < thresholds.yellowCpi()
                || backlog > thresholds.yellowDefectBacklog()) {
            return ReferenceLevel.YELLOW;
        }
        return ReferenceLevel.GREEN;
    }
}
