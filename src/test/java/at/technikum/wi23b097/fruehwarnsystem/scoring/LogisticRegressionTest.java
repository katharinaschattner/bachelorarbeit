package at.technikum.wi23b097.fruehwarnsystem.scoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Tests der selbst implementierten logistischen Regression (TA-04, FA-06). */
class LogisticRegressionTest {

    /** Merkmal 0 trennt die Klassen, Merkmal 1 ist bedeutungslos; nur wenige Positive (unausgewogen). */
    private static final double[][] X = {
            {-1.0, 0.5}, {-0.8, -0.5}, {-1.2, 0.1}, {-0.5, -0.2}, {-0.9, 0.3}, {-0.7, -0.1}, {1.1, 0.2}, {0.9, -0.3}};
    private static final int[] LABELS = {0, 0, 0, 0, 0, 0, 1, 1};

    @Test
    void learnsPositiveWeightForSeparatingFeature() {
        LogisticRegression.Result result = LogisticRegression.train(X, LABELS, 0.1, 2000, 0.01);

        assertThat(result.weights()[0]).isGreaterThan(1.0);
        assertThat(Math.abs(result.weights()[1])).isLessThan(result.weights()[0] / 5);
    }

    @Test
    void trainingIsDeterministic() {
        LogisticRegression.Result first = LogisticRegression.train(X, LABELS, 0.1, 500, 0.01);
        LogisticRegression.Result second = LogisticRegression.train(X, LABELS, 0.1, 500, 0.01);

        assertThat(second.intercept()).isEqualTo(first.intercept());
        assertThat(second.weights()).containsExactly(first.weights());
    }

    @Test
    void classWeightsBalanceBothClasses() {
        LogisticRegression.Result result = LogisticRegression.train(X, LABELS, 0.1, 1, 0.0);

        // n / (2 · n_c): 8 / (2 · 2) = 2 und 8 / (2 · 6) ≈ 0,667
        assertThat(result.positiveClassWeight()).isCloseTo(2.0, within(1e-12));
        assertThat(result.negativeClassWeight()).isCloseTo(8.0 / 12, within(1e-12));
    }

    @Test
    void strongerL2ShrinksWeights() {
        double weak = LogisticRegression.train(X, LABELS, 0.1, 2000, 0.0).weights()[0];
        double strong = LogisticRegression.train(X, LABELS, 0.1, 2000, 1.0).weights()[0];

        assertThat(strong).isLessThan(weak);
    }

    @Test
    void needsBothClasses() {
        assertThatThrownBy(() -> LogisticRegression.train(X, new int[X.length], 0.1, 10, 0.01))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sigmoidIsStableForLargeValues() {
        assertThat(LogisticRegression.sigmoid(0)).isEqualTo(0.5);
        assertThat(LogisticRegression.sigmoid(1000)).isEqualTo(1.0);
        assertThat(LogisticRegression.sigmoid(-1000)).isEqualTo(0.0);
        assertThat(LogisticRegression.sigmoid(-2)).isCloseTo(1 - LogisticRegression.sigmoid(2), within(1e-15));
    }
}
