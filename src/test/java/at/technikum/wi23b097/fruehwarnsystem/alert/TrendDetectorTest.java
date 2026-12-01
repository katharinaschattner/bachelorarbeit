package at.technikum.wi23b097.fruehwarnsystem.alert;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Trend-Kennzeichen: 3 Anstiege in Folge und insgesamt ≥ 10 Punkte (FA-05). */
class TrendDetectorTest {

    @Test
    void threeRisesWithAtLeastTenPointsSetTheFlag() {
        assertThat(TrendDetector.isRising(List.of(20.0, 23.0, 27.0, 30.0), 3, 10)).isTrue();
        assertThat(TrendDetector.isRising(List.of(5.0, 20.0, 23.0, 27.0, 30.0), 3, 10)).isTrue();
    }

    @Test
    void lessThanTenPointsOrAPauseOrTooFewWeeksDoNot() {
        assertThat(TrendDetector.isRising(List.of(20.0, 23.0, 26.0, 29.9), 3, 10)).isFalse();
        assertThat(TrendDetector.isRising(List.of(20.0, 30.0, 30.0, 40.0), 3, 10)).isFalse();
        assertThat(TrendDetector.isRising(List.of(20.0, 30.0, 40.0), 3, 10)).isFalse();
    }

    @Test
    void ruleIsConfigurable() {
        assertThat(TrendDetector.isRising(List.of(20.0, 23.0, 26.0), 2, 5)).isTrue();
    }
}
