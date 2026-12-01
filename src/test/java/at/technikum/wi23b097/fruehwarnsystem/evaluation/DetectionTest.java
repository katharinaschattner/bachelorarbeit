package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.Scenario;
import at.technikum.wi23b097.fruehwarnsystem.evaluation.Detection.Timeline;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Erkennungsrate, Vorlaufzeit und Falschalarme an Spielbeispielen (H3, TA-11). */
class DetectionTest {

    /** Projekt mit den Wochen 1–12, Problembeginn in Woche 1; gewarnt in den angegebenen Wochen. */
    private static Timeline timeline(String id, Scenario scenario, Integer criticalWeek, int... warningWeeks) {
        return withTrigger(id, scenario, criticalWeek == null ? null : 1, criticalWeek, warningWeeks);
    }

    private static Timeline withTrigger(String id, Scenario scenario, Integer triggerWeek, Integer criticalWeek,
                                        int... warningWeeks) {
        List<Integer> weeks = IntStream.rangeClosed(1, 12).boxed().toList();
        List<Boolean> warnings = weeks.stream()
                .map(week -> IntStream.of(warningWeeks).anyMatch(warning -> warning == week)).toList();
        return new Timeline(id, scenario, triggerWeek, criticalWeek, weeks, warnings);
    }

    @Test
    void leadTimeIsCriticalWeekMinusFirstWarning() {
        Detection.Result result = Detection.evaluate(List.of(
                timeline("P1", Scenario.COST_OVERRUN, 10, 6, 7, 11),
                timeline("P2", Scenario.SCHEDULE_DRIFT, 8, 7)));

        assertThat(result.problemCases()).isEqualTo(2);
        assertThat(result.detected()).isEqualTo(2);
        assertThat(result.detectionRate()).isEqualTo(1.0);
        assertThat(result.leadTimes()).containsExactly(4.0, 1.0);
        assertThat(result.meanLeadTime()).isEqualTo(2.5);
        assertThat(result.medianLeadTime()).isEqualTo(2.5);
    }

    @Test
    void warningInOrAfterCriticalWeekIsNotADetection() {
        Detection.Result result = Detection.evaluate(List.of(
                timeline("P1", Scenario.QUALITY_ISSUE, 10, 10, 11),
                timeline("P2", Scenario.QUALITY_ISSUE, 9),
                timeline("P3", Scenario.QUALITY_ISSUE, 9, 3)));

        assertThat(result.detected()).isEqualTo(1);
        assertThat(result.detectionRate()).isEqualTo(1.0 / 3);
        assertThat(result.leadTimes()).containsExactly(6.0);
    }

    @Test
    void fromTriggerCountsOnlyWarningsFromProblemStart() {
        Detection.Result result = Detection.evaluate(List.of(
                // Warnung in Woche 2 vor dem Problembeginn (Woche 5), dann ab Woche 7
                withTrigger("P1", Scenario.COST_OVERRUN, 5, 10, 2, 7, 8),
                // nur eine frühe Warnung vor dem Problembeginn
                withTrigger("P2", Scenario.SCOPE_CREEP, 6, 11, 3),
                // Warnung genau in der Woche des Problembeginns zählt
                withTrigger("P3", Scenario.SCHEDULE_DRIFT, 4, 9, 4)));

        assertThat(result.detected()).isEqualTo(3);
        assertThat(result.leadTimes()).containsExactly(8.0, 8.0, 5.0);
        assertThat(result.detectedFromTrigger()).isEqualTo(2);
        assertThat(result.detectionRateFromTrigger()).isEqualTo(2.0 / 3);
        assertThat(result.leadTimesFromTrigger()).containsExactly(3.0, 5.0);
        assertThat(result.meanLeadTimeFromTrigger()).isEqualTo(4.0);
        assertThat(result.medianLeadTimeFromTrigger()).isEqualTo(4.0);
    }

    @Test
    void falseAlarmsCountOnlyNormalProjectsAndAffectedProjectsAreSeparate() {
        Detection.Result result = Detection.evaluate(List.of(
                timeline("N1", Scenario.NORMAL, null, 12),
                timeline("N2", Scenario.NORMAL, null),
                timeline("N3", Scenario.NORMAL, null),
                timeline("N4", Scenario.NORMAL, null, 2, 3),
                timeline("A1", Scenario.SCOPE_CREEP, null, 5),
                timeline("A2", Scenario.RESOURCE_BOTTLENECK, null)));

        assertThat(result.problemCases()).isZero();
        assertThat(result.detectionRate()).isNaN();
        assertThat(result.normalProjects()).isEqualTo(4);
        assertThat(result.falseAlarms()).isEqualTo(2);
        assertThat(result.falseAlarmRate()).isEqualTo(0.5);
        assertThat(result.affectedProjects()).isEqualTo(2);
        assertThat(result.affectedWarned()).isEqualTo(1);
        assertThat(result.meanLeadTime()).isNaN();
    }
}
