package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Statistische Kennzahlen der Evaluation an Beispielen mit bekanntem Ergebnis (TA-11). */
class StatsTest {

    private static final List<Double> VALUES = List.of(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0);

    @Test
    void meanAndStandardDeviations() {
        assertThat(Stats.mean(VALUES)).isEqualTo(5.0);
        // Σ (x − 5)² = 32: Stichprobe √(32/7), Population √(32/8) = 2
        assertThat(Stats.standardDeviation(VALUES)).isCloseTo(Math.sqrt(32.0 / 7), within(1e-12));
        assertThat(Stats.populationStandardDeviation(new double[]{2, 4, 4, 4, 5, 5, 7, 9})).isEqualTo(2.0);
        assertThat(Stats.populationStandardDeviation(new double[]{3, 3, 3})).isZero();
        assertThat(Stats.standardDeviation(List.of(1.0))).isZero();
    }

    @Test
    void medianForOddAndEvenCounts() {
        assertThat(Stats.median(List.of(5.0, 1.0, 3.0))).isEqualTo(3.0);
        assertThat(Stats.median(List.of(4.0, 1.0, 3.0, 2.0))).isEqualTo(2.5);
        assertThat(Stats.median(List.of())).isNaN();
    }

    @Test
    void spearmanOfRankings() {
        assertThat(Stats.spearman(new int[]{1, 2, 3, 4, 5}, new int[]{1, 2, 3, 4, 5})).isEqualTo(1.0);
        assertThat(Stats.spearman(new int[]{1, 2, 3, 4, 5}, new int[]{5, 4, 3, 2, 1})).isEqualTo(-1.0);
        // Zwei benachbarte Ränge vertauscht: Σ d² = 2, ρ = 1 − 6·2 / (3·8) = 0,5
        assertThat(Stats.spearman(new int[]{1, 2, 3}, new int[]{1, 3, 2})).isEqualTo(0.5);
        // Bei fünf Faktoren: ρ = 1 − 12/120 = 0,9
        assertThat(Stats.spearman(new int[]{1, 2, 3, 4, 5}, new int[]{2, 1, 3, 4, 5})).isCloseTo(0.9, within(1e-12));
    }

    @Test
    void summaryIgnoresValuesThatCouldNotBeComputed() {
        Stats.Summary summary = Stats.summarize(List.of(1.0, Double.NaN, 3.0));

        assertThat(summary.n()).isEqualTo(2);
        assertThat(summary.mean()).isEqualTo(2.0);
        assertThat(summary.standardDeviation()).isCloseTo(Math.sqrt(2), within(1e-12));
        assertThat(summary.min()).isEqualTo(1.0);
        assertThat(summary.max()).isEqualTo(3.0);
        assertThat(Stats.summarize(List.of(Double.NaN)).n()).isZero();
    }
}
