package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;

import java.util.List;

/**
 * Standardisierung der risikoorientierten Indikatorwerte zu z-Werten (Konzept Abschnitt 4).
 * <p>
 * Umsetzung FA-08 (vergleichbare Beiträge) und TA-03: Mittelwert und Standardabweichung werden nur aus den
 * Trainingsdaten bestimmt. Nicht bewertbare Indikatoren (unbekannt oder zu wenig Historie) erhalten z = 0,
 * also den Trainingsmittelwert und damit den Beitrag 0; das wird gezählt bzw. in der Bewertung ausgewiesen.
 *
 * @param means              Mittelwert je Indikator (Reihenfolge {@link IndicatorCode#values()})
 * @param standardDeviations Standardabweichung je Indikator (mindestens {@value #MIN_STANDARD_DEVIATION})
 * @param imputedCounts      Anzahl nicht bewertbarer Werte je Indikator in den Trainingsdaten
 */
public record Standardizer(double[] means, double[] standardDeviations, int[] imputedCounts) {

    /** Untergrenze, damit ein (fast) konstanter Indikator keine Division durch 0 erzeugt. */
    static final double MIN_STANDARD_DEVIATION = 1e-9;

    /** Bestimmt Mittelwert und Standardabweichung (n − 1) aus den bewertbaren Werten der Beobachtungen. */
    public static Standardizer fit(List<Observation> training) {
        IndicatorCode[] codes = IndicatorCode.values();
        double[] means = new double[codes.length];
        double[] deviations = new double[codes.length];
        int[] imputed = new int[codes.length];
        for (int j = 0; j < codes.length; j++) {
            double sum = 0;
            int count = 0;
            for (Observation observation : training) {
                Double value = observation.indicators().get(codes[j]).riskValue();
                if (value == null) {
                    imputed[j]++;
                } else {
                    sum += value;
                    count++;
                }
            }
            double mean = count == 0 ? 0 : sum / count;
            double squares = 0;
            for (Observation observation : training) {
                Double value = observation.indicators().get(codes[j]).riskValue();
                if (value != null) {
                    squares += (value - mean) * (value - mean);
                }
            }
            means[j] = mean;
            deviations[j] = Math.max(MIN_STANDARD_DEVIATION, count < 2 ? 0 : Math.sqrt(squares / (count - 1)));
        }
        return new Standardizer(means, deviations, imputed);
    }

    /** z-Wert eines Indikators; nicht bewertbar → 0. */
    public static double z(IndicatorValue value, double mean, double standardDeviation) {
        Double risk = value.riskValue();
        return risk == null ? 0 : (risk - mean) / standardDeviation;
    }

    /** z-Werte aller Indikatoren einer Beobachtung (Reihenfolge {@link IndicatorCode#values()}). */
    public double[] z(Observation observation) {
        IndicatorCode[] codes = IndicatorCode.values();
        double[] z = new double[codes.length];
        for (int j = 0; j < codes.length; j++) {
            z[j] = z(observation.indicators().get(codes[j]), means[j], standardDeviations[j]);
        }
        return z;
    }
}
