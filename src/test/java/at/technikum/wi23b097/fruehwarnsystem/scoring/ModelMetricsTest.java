package at.technikum.wi23b097.fruehwarnsystem.scoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Tests der Gütemaße AUC, Recall und Precision (FA-20, TA-11). */
class ModelMetricsTest {

    @Test
    void aucIsOneForPerfectRankingAndHalfForTies() {
        assertThat(ModelMetrics.auc(new double[]{10, 20, 80, 90}, new int[]{0, 0, 1, 1})).isEqualTo(1.0);
        assertThat(ModelMetrics.auc(new double[]{50, 50, 50, 50}, new int[]{0, 1, 0, 1})).isEqualTo(0.5);
        assertThat(ModelMetrics.auc(new double[]{90, 80, 20, 10}, new int[]{0, 0, 1, 1})).isEqualTo(0.0);
    }

    @Test
    void aucCountsPairsCorrectly() {
        // Paare (positiv, negativ): (30,10) ✓, (30,40) ✗, (60,10) ✓, (60,40) ✓ → 3 von 4
        assertThat(ModelMetrics.auc(new double[]{10, 30, 40, 60}, new int[]{0, 1, 0, 1})).isCloseTo(0.75, within(1e-12));
    }

    @Test
    void recallAndPrecisionAtThreshold() {
        double[] scores = {10, 45, 75, 80, 50};
        int[] labels = {0, 1, 1, 0, 0};

        assertThat(ModelMetrics.recall(scores, labels, 40)).isEqualTo(1.0);
        assertThat(ModelMetrics.precision(scores, labels, 40)).isCloseTo(0.5, within(1e-12));
        assertThat(ModelMetrics.recall(scores, labels, 70)).isEqualTo(0.5);
        assertThat(ModelMetrics.precision(scores, labels, 70)).isEqualTo(0.5);
        assertThat(ModelMetrics.precision(scores, labels, 95)).isZero();
    }
}
