package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.evaluation.SensitivityEvaluation.ThresholdRow;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Wahl der empfohlenen Rot-Schwelle nur aus den Trainingskennzahlen (H4, TA-11). */
class SensitivityEvaluationTest {

    /** Ergebnis mit 10 Problemfällen und 10 unauffälligen Projekten. */
    private static Detection.Result result(int detected, int falseAlarms) {
        return new Detection.Result(10, detected, List.of(), detected, List.of(), 10, falseAlarms, 0, 0);
    }

    @Test
    void choosesLargestDetectionMinusFalseAlarmsOnTrainingAndLowerThresholdOnTie() {
        List<ThresholdRow> rows = List.of(
                new ThresholdRow(50, result(9, 6), result(10, 0)),  // 0,3
                new ThresholdRow(55, result(8, 3), result(0, 10)),  // 0,5
                new ThresholdRow(60, result(7, 2), result(0, 10)),  // 0,5
                new ThresholdRow(65, result(5, 1), result(10, 0))); // 0,4

        ThresholdRow best = SensitivityEvaluation.recommended(rows);

        assertThat(best.redThreshold()).isEqualTo(55);
    }
}
