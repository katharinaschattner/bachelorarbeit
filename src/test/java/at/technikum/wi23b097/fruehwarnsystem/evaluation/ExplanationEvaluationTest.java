package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Sparsamkeit der Erklärung: Anzahl Faktoren für 80 % der absoluten Beiträge (H2, TA-11). */
class ExplanationEvaluationTest {

    @Test
    void countsLargestAbsoluteContributionsUntilEightyPercent() {
        // |Beiträge| 5, 3, 1, 1 → Summe 10; 5 + 3 = 8 = 80 %
        assertThat(ExplanationEvaluation.factorsFor(new double[]{1, -3, 5, 1}, 0.8)).isEqualTo(2);
        // gleich große Beiträge: 3 von 4 ergeben nur 75 %
        assertThat(ExplanationEvaluation.factorsFor(new double[]{1, 1, 1, 1}, 0.8)).isEqualTo(4);
        // ein Faktor dominiert
        assertThat(ExplanationEvaluation.factorsFor(new double[]{9, 0.5, 0.5, 0}, 0.8)).isEqualTo(1);
        assertThat(ExplanationEvaluation.factorsFor(new double[]{0, 0, 0}, 0.8)).isZero();
    }
}
