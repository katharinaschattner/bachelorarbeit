package at.technikum.wi23b097.fruehwarnsystem.scoring;

/**
 * Selbst implementierte logistische Regression (Konzept 5.2), ohne ML-Framework.
 * <p>
 * Umsetzung TA-04 (interpretierbares lineares Modell) und FA-06 (deterministisch):
 * <ul>
 *     <li>Logit z = b0 + Σ wⱼ · xⱼ, Wahrscheinlichkeit σ(z) = 1 / (1 + e^(−z)).</li>
 *     <li>Training: Gradientenabstieg über alle Beobachtungen (Batch), Startwerte 0, feste Lernrate und feste
 *     Anzahl Iterationen; die Summen werden immer in derselben Reihenfolge gebildet.</li>
 *     <li>L2-Regularisierung λ · wⱼ auf die Gewichte, nicht auf b0.</li>
 *     <li>Ausgeglichene Klassengewichte für unausgewogene Daten: Gewicht der Klasse c = n / (2 · n_c). Beide
 *     Klassen tragen dadurch gleich viel zum Fehler bei.</li>
 * </ul>
 */
public final class LogisticRegression {

    /**
     * Ergebnis des Trainings.
     *
     * @param intercept           b0
     * @param weights             wⱼ
     * @param positiveClassWeight Gewicht der Beobachtungen mit Label 1
     * @param negativeClassWeight Gewicht der Beobachtungen mit Label 0
     */
    public record Result(double intercept, double[] weights, double positiveClassWeight, double negativeClassWeight) {
    }

    private LogisticRegression() {
    }

    /**
     * @param x      standardisierte Merkmale, eine Zeile je Beobachtung
     * @param labels 0 oder 1 je Beobachtung
     */
    public static Result train(double[][] x, int[] labels, double learningRate, int iterations, double l2Strength) {
        int n = x.length;
        int features = n == 0 ? 0 : x[0].length;
        int positives = 0;
        for (int label : labels) {
            positives += label;
        }
        if (positives == 0 || positives == n) {
            throw new IllegalArgumentException("Training braucht Beobachtungen beider Klassen");
        }
        double positiveWeight = (double) n / (2.0 * positives);
        double negativeWeight = (double) n / (2.0 * (n - positives));

        double intercept = 0;
        double[] weights = new double[features];
        for (int iteration = 0; iteration < iterations; iteration++) {
            double interceptGradient = 0;
            double[] gradient = new double[features];
            for (int i = 0; i < n; i++) {
                double error = sigmoid(logit(intercept, weights, x[i])) - labels[i];
                double weighted = (labels[i] == 1 ? positiveWeight : negativeWeight) * error;
                interceptGradient += weighted;
                for (int j = 0; j < features; j++) {
                    gradient[j] += weighted * x[i][j];
                }
            }
            intercept -= learningRate * interceptGradient / n;
            for (int j = 0; j < features; j++) {
                weights[j] -= learningRate * (gradient[j] / n + l2Strength * weights[j]);
            }
        }
        return new Result(intercept, weights, positiveWeight, negativeWeight);
    }

    /** z = b0 + Σ wⱼ · xⱼ (Summe in fester Reihenfolge). */
    public static double logit(double intercept, double[] weights, double[] x) {
        double z = intercept;
        for (int j = 0; j < weights.length; j++) {
            z += weights[j] * x[j];
        }
        return z;
    }

    /** σ(z) = 1 / (1 + e^(−z)), numerisch stabil auch für große |z|. */
    public static double sigmoid(double z) {
        if (z >= 0) {
            return 1 / (1 + Math.exp(-z));
        }
        double e = Math.exp(z);
        return e / (1 + e);
    }
}
