package at.technikum.wi23b097.fruehwarnsystem.scoring;

import java.util.Arrays;
import java.util.Comparator;

/**
 * Gütemaße eines Modells auf Testdaten (Konzept 5.2: AUC, Recall, Precision).
 * <p>
 * Umsetzung FA-20 (teilw.) und TA-11.
 */
public final class ModelMetrics {

    private ModelMetrics() {
    }

    /**
     * Fläche unter der ROC-Kurve: Wahrscheinlichkeit, dass eine zufällige positive Beobachtung einen höheren Score
     * hat als eine zufällige negative (Mann-Whitney-U; gleiche Scores zählen halb).
     */
    public static double auc(double[] scores, int[] labels) {
        Integer[] order = new Integer[scores.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator.comparingDouble(i -> scores[i]));
        double[] ranks = new double[scores.length];
        int i = 0;
        while (i < order.length) {
            int j = i;
            while (j + 1 < order.length && scores[order[j + 1]] == scores[order[i]]) {
                j++;
            }
            double averageRank = (i + j) / 2.0 + 1;
            for (int k = i; k <= j; k++) {
                ranks[order[k]] = averageRank;
            }
            i = j + 1;
        }
        long positives = Arrays.stream(labels).filter(label -> label == 1).count();
        long negatives = labels.length - positives;
        double positiveRankSum = 0;
        for (int k = 0; k < labels.length; k++) {
            if (labels[k] == 1) {
                positiveRankSum += ranks[k];
            }
        }
        return (positiveRankSum - positives * (positives + 1) / 2.0) / (positives * (double) negatives);
    }

    /** Anteil der positiven Beobachtungen mit Score ≥ Schwelle. */
    public static double recall(double[] scores, int[] labels, double threshold) {
        int truePositives = 0;
        int positives = 0;
        for (int i = 0; i < scores.length; i++) {
            if (labels[i] == 1) {
                positives++;
                if (scores[i] >= threshold) {
                    truePositives++;
                }
            }
        }
        return positives == 0 ? 0 : (double) truePositives / positives;
    }

    /** Anteil der Beobachtungen mit Score ≥ Schwelle, die tatsächlich positiv sind. */
    public static double precision(double[] scores, int[] labels, double threshold) {
        int truePositives = 0;
        int predicted = 0;
        for (int i = 0; i < scores.length; i++) {
            if (scores[i] >= threshold) {
                predicted++;
                if (labels[i] == 1) {
                    truePositives++;
                }
            }
        }
        return predicted == 0 ? 0 : (double) truePositives / predicted;
    }
}
