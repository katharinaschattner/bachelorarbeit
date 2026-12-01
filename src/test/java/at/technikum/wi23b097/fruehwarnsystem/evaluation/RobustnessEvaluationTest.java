package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorStatus;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** Messrauschen und Schwellennähe für H1 (b) (TA-11). */
class RobustnessEvaluationTest {

    private static IndicatorSet set(double spi, double cpi, double defectBacklog) {
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
        for (IndicatorCode code : IndicatorCode.values()) {
            double value = switch (code) {
                case SPI -> spi;
                case CPI -> cpi;
                case DEFECT_BACKLOG -> defectBacklog;
                default -> 1.0;
            };
            values.put(code, new IndicatorValue(code, value, IndicatorStatus.OK, List.of(), null));
        }
        values.put(IndicatorCode.SPI_TREND, new IndicatorValue(IndicatorCode.SPI_TREND, null,
                IndicatorStatus.INSUFFICIENT_HISTORY, List.of(), null));
        return new IndicatorSet("P1", 5, values);
    }

    @Test
    void noiseIsBoundedDeterministicAndKeepsMissingValues() {
        IndicatorSet base = set(1.0, 1.0, 1.0);

        IndicatorSet first = RobustnessEvaluation.perturb(base, 0.02, new Random(7));
        IndicatorSet second = RobustnessEvaluation.perturb(base, 0.02, new Random(7));

        assertThat(first).isEqualTo(second);
        assertThat(first.get(IndicatorCode.SPI_TREND).value()).isNull();
        for (IndicatorCode code : IndicatorCode.values()) {
            if (code != IndicatorCode.SPI_TREND) {
                assertThat(first.get(code).value()).isBetween(0.98, 1.02);
            }
        }
        assertThat(first.get(IndicatorCode.SPI).value()).isNotEqualTo(1.0);
    }

    @Test
    void nearReferenceThresholdUsesRelativeDistance() {
        // SPI 0,86 liegt 1,2 % über der Rot-Schwelle 0,85
        assertThat(RobustnessEvaluation.nearReferenceThreshold(set(0.86, 1.0, 1.0), 0.05)).isTrue();
        // Fehlerrückstau 1,75 liegt 2,8 % unter der Rot-Schwelle 1,8
        assertThat(RobustnessEvaluation.nearReferenceThreshold(set(1.1, 1.1, 1.75), 0.05)).isTrue();
        // 1,0 liegt 5,3 % über der Gelb-Schwelle 0,95; Fehlerrückstau 1,0 weit unter 1,3
        assertThat(RobustnessEvaluation.nearReferenceThreshold(set(1.0, 1.0, 1.0), 0.05)).isFalse();
    }

    @Test
    void sampleIsDeterministicAndWithoutDuplicates() {
        List<Integer> items = List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);

        List<Integer> sample = RobustnessEvaluation.sample(items, 4, new Random(1));

        assertThat(sample).hasSize(4).doesNotHaveDuplicates().isEqualTo(RobustnessEvaluation.sample(items, 4,
                new Random(1)));
        assertThat(RobustnessEvaluation.sample(items, 20, new Random(1))).hasSize(10);
    }
}
