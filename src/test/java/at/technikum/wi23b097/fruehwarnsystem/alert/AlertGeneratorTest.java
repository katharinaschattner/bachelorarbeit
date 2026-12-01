package at.technikum.wi23b097.fruehwarnsystem.alert;

import at.technikum.wi23b097.fruehwarnsystem.alert.AlertGenerator.LevelIncrease;
import at.technikum.wi23b097.fruehwarnsystem.alert.AlertGenerator.WeekLevel;
import org.junit.jupiter.api.Test;

import java.util.List;

import static at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel.GREEN;
import static at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel.RED;
import static at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel.YELLOW;
import static org.assertj.core.api.Assertions.assertThat;

/** Alert bei Wechsel in eine höhere Stufe (FA-04). */
class AlertGeneratorTest {

    @Test
    void everyIncreaseCreatesAnAlertButNotStayingOrFalling() {
        List<LevelIncrease> increases = AlertGenerator.increases(List.of(
                new WeekLevel(1, GREEN), new WeekLevel(2, YELLOW), new WeekLevel(3, YELLOW),
                new WeekLevel(4, RED), new WeekLevel(5, GREEN), new WeekLevel(6, RED)));

        assertThat(increases).containsExactly(
                new LevelIncrease(2, YELLOW, GREEN),
                new LevelIncrease(4, RED, YELLOW),
                new LevelIncrease(6, RED, GREEN));
    }

    @Test
    void firstAssessmentYellowOrRedCountsAsIncreaseFromNoAssessment() {
        assertThat(AlertGenerator.increases(List.of(new WeekLevel(3, RED), new WeekLevel(4, RED))))
                .containsExactly(new LevelIncrease(3, RED, null));
        assertThat(AlertGenerator.increases(List.of(new WeekLevel(1, GREEN)))).isEmpty();
    }
}
