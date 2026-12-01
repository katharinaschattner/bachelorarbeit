package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import java.util.Arrays;
import java.util.List;

/**
 * Einfache statistische Kennzahlen für die Evaluation.
 * <p>
 * Umsetzung TA-11: Mittelwert, Standardabweichung (Stichprobe, n − 1), Minimum, Maximum, Median und
 * Spearman-Rangkorrelation – selbst implementiert, damit jede Zahl nachvollziehbar ist.
 */
public final class Stats {

    /** Zusammenfassung einer Kennzahl über mehrere Seeds. */
    public record Summary(int n, double mean, double standardDeviation, double min, double max) {
    }

    private Stats() {
    }

    public static double mean(List<Double> values) {
        return values.isEmpty() ? Double.NaN : values.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
    }

    /** Stichproben-Standardabweichung (n − 1); 0 bei weniger als zwei Werten. */
    public static double standardDeviation(List<Double> values) {
        if (values.size() < 2) {
            return 0;
        }
        double mean = mean(values);
        double squares = values.stream().mapToDouble(value -> (value - mean) * (value - mean)).sum();
        return Math.sqrt(squares / (values.size() - 1));
    }

    /** Populations-Standardabweichung (n), z. B. für die Streuung wiederholter Bewertungen derselben Beobachtung. */
    public static double populationStandardDeviation(double[] values) {
        double mean = Arrays.stream(values).average().orElse(0);
        double squares = Arrays.stream(values).map(value -> (value - mean) * (value - mean)).sum();
        return values.length == 0 ? 0 : Math.sqrt(squares / values.length);
    }

    public static double median(List<Double> values) {
        if (values.isEmpty()) {
            return Double.NaN;
        }
        double[] sorted = values.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        int middle = sorted.length / 2;
        return sorted.length % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
    }

    public static Summary summarize(List<Double> values) {
        List<Double> finite = values.stream().filter(value -> !Double.isNaN(value)).toList();
        if (finite.isEmpty()) {
            return new Summary(0, Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        }
        return new Summary(finite.size(), mean(finite), standardDeviation(finite),
                finite.stream().mapToDouble(Double::doubleValue).min().orElseThrow(),
                finite.stream().mapToDouble(Double::doubleValue).max().orElseThrow());
    }

    /**
     * Spearman-Rangkorrelation zweier gleich langer Rangfolgen ohne Bindungen:
     * ρ = 1 − 6 Σ dᵢ² / (n (n² − 1)).
     */
    public static double spearman(int[] ranksA, int[] ranksB) {
        int n = ranksA.length;
        if (n < 2) {
            return 1;
        }
        double sumSquares = 0;
        for (int i = 0; i < n; i++) {
            double difference = ranksA[i] - ranksB[i];
            sumSquares += difference * difference;
        }
        return 1 - 6 * sumSquares / (n * ((double) n * n - 1));
    }
}
