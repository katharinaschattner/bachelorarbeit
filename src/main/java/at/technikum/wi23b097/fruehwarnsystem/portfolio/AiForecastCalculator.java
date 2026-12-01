package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.AiForecast.Driver;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.AiForecast.ForecastLevel;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskAssessment;

import java.util.List;

/**
 * Rein rechnende Logik der KI-Prognose (ohne Oberfläche und Datenbank, daher unit-testbar).
 * <p>
 * Umsetzung TA-04, FA-10 und FA-05 (siehe {@link AiForecast}):
 * <ul>
 *     <li>Prognosestufe aus dem gespeicherten Risikowert und den Schwellen der Konfiguration.</li>
 *     <li>Treiber: die {@value #MAX_DRIVERS} Faktoren mit den meisten positiven Risikopunkten.</li>
 *     <li>Trendfortschreibung (festgelegt 2026-11-25): nur bei gesetztem Trend-Kennzeichen und nur unterhalb der
 *     Rot-Schwelle. Steigung der Regressionsgeraden durch die letzten {@value #TREND_WINDOW} Risikowerte;
 *     N = aufgerundet (Rot-Schwelle − aktueller Wert) / Steigung, angezeigt nur bei N ≤
 *     {@value #MAX_PROJECTION_WEEKS}.</li>
 * </ul>
 */
public final class AiForecastCalculator {

    /** Anzahl der Treiber in der Prognose. */
    public static final int MAX_DRIVERS = 2;

    /** Anzahl der letzten Risikowerte, aus denen die Steigung bestimmt wird. */
    public static final int TREND_WINDOW = 3;

    /** Weiter als diese Anzahl Wochen wird nicht fortgeschrieben. */
    public static final int MAX_PROJECTION_WEEKS = 8;

    private AiForecastCalculator() {
    }

    /**
     * @param risk   Bewertung der Woche (für die Treiber)
     * @param score  gespeicherter Risikowert der Woche
     * @param scores Risikowerte des Projekts bis einschließlich dieser Woche, in Wochenreihenfolge
     * @param trend  Trend-Kennzeichen der gespeicherten Bewertung
     */
    public static AiForecast forecast(RiskAssessment risk, double score, ConfigVersion config, int horizonWeeks,
                                      List<Double> scores, boolean trend) {
        return new AiForecast(level(score, config), horizonWeeks, drivers(risk),
                weeksToRed(scores, trend, config.getRedThreshold()));
    }

    /** Prognosestufe mit denselben Grenzen wie die Warnstufe. */
    public static ForecastLevel level(double score, ConfigVersion config) {
        return ForecastLevel.of(config.levelFor(score));
    }

    /** Die stärksten risikoerhöhenden Faktoren ({@link RiskAssessment#strongestDrivers}). */
    public static List<Driver> drivers(RiskAssessment risk) {
        return risk.strongestDrivers(MAX_DRIVERS).stream()
                .map(factor -> new Driver(factor.code().getRiskLabel(), factor.riskPoints()))
                .toList();
    }

    /**
     * Wochen bis zur Rot-Schwelle bei gleichbleibendem Trend oder {@code null}.
     *
     * @param scores Risikowerte in Wochenreihenfolge, der letzte ist die aktuelle Woche
     */
    public static Integer weeksToRed(List<Double> scores, boolean trend, double redThreshold) {
        if (!trend || scores.size() < TREND_WINDOW) {
            return null;
        }
        double current = scores.getLast();
        double slope = slope(scores.subList(scores.size() - TREND_WINDOW, scores.size()));
        if (current >= redThreshold || slope <= 0) {
            return null;
        }
        int weeks = (int) Math.ceil((redThreshold - current) / slope);
        return weeks <= MAX_PROJECTION_WEEKS ? weeks : null;
    }

    /** Steigung der Regressionsgeraden durch (0, y₀), (1, y₁), … (Kleinste-Quadrate-Methode, Punkte je Woche). */
    static double slope(List<Double> values) {
        int n = values.size();
        double meanX = (n - 1) / 2.0;
        double meanY = values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double numerator = 0;
        double denominator = 0;
        for (int i = 0; i < n; i++) {
            numerator += (i - meanX) * (values.get(i) - meanY);
            denominator += (i - meanX) * (i - meanX);
        }
        return denominator == 0 ? 0 : numerator / denominator;
    }
}
