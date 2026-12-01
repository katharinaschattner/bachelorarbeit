package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.GroundTruth;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.Scenario;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment.Partition;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorStatus;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Tests zu Zielgröße, Aufteilung nach Projekten und Standardisierung (Konzept 5.1/5.2, FA-20). */
class TrainingDataTest {

    /** Indikatoren eines Projekts für die Wochen 1..weeks; SPI = spi, übrige Indikatoren 0. */
    static List<IndicatorSet> sets(String projectId, int weeks, double spi) {
        List<IndicatorSet> sets = new ArrayList<>();
        for (int week = 1; week <= weeks; week++) {
            Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
            for (IndicatorCode code : IndicatorCode.values()) {
                double value = code == IndicatorCode.SPI ? spi : 0.0;
                values.put(code, new IndicatorValue(code, value, IndicatorStatus.OK, List.of(), null));
            }
            sets.add(new IndicatorSet(projectId, week, values));
        }
        return sets;
    }

    @Test
    void labelIsOneInTheFourWeeksBeforeCriticalWeekAndLaterWeeksAreDropped() {
        Map<String, List<IndicatorSet>> indicators = Map.of("A", sets("A", 12, 1.0), "B", sets("B", 6, 1.0));
        Map<String, GroundTruth> truth = Map.of(
                "A", new GroundTruth("A", Scenario.SCHEDULE_DRIFT, 3, 9),
                "B", new GroundTruth("B", Scenario.NORMAL, null, null));

        List<Observation> observations = TrainingDataBuilder.build(indicators, truth, 4);

        List<Observation> a = observations.stream().filter(o -> o.projectId().equals("A")).toList();
        assertThat(a).extracting(Observation::week).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
        assertThat(a).extracting(Observation::label).containsExactly(0, 0, 0, 0, 1, 1, 1, 1);
        assertThat(observations.stream().filter(o -> o.projectId().equals("B")))
                .hasSize(6).allSatisfy(o -> assertThat(o.label()).isZero());
    }

    @Test
    void splitIsByProjectStratifiedByScenarioAndDeterministic() {
        Map<String, GroundTruth> truth = new TreeMap<>();
        for (int i = 1; i <= 20; i++) {
            truth.put("N" + i, new GroundTruth("N" + i, Scenario.NORMAL, null, null));
        }
        for (int i = 1; i <= 10; i++) {
            truth.put("Q" + i, new GroundTruth("Q" + i, Scenario.QUALITY_ISSUE, 5, 9));
        }

        List<ProjectAssignment> split = ProjectSplit.assign(truth, 0.3, 42);

        assertThat(split).hasSize(30);
        assertThat(split.stream().filter(a -> a.getPartition() == Partition.TEST && a.getScenario().equals("NORMAL")))
                .hasSize(6);
        assertThat(split.stream().filter(a -> a.getPartition() == Partition.TEST && a.getScenario().equals("QUALITY_ISSUE")))
                .hasSize(3);
        assertThat(ProjectSplit.assign(truth, 0.3, 42)).extracting(ProjectAssignment::getPartition)
                .containsExactlyElementsOf(split.stream().map(ProjectAssignment::getPartition).toList());
    }

    @Test
    void standardizerUsesOnlyAssessableValuesAndCountsTheOthers() {
        List<IndicatorSet> sets = new ArrayList<>(sets("A", 3, 1.0));
        // SPI 0,8 und 1,2 → risikoorientiert 0,2 und −0,2; Woche 3 ohne Wert
        sets.set(0, withSpi(sets.get(0), 0.8));
        sets.set(1, withSpi(sets.get(1), 1.2));
        sets.set(2, withSpi(sets.get(2), null));
        List<Observation> observations = sets.stream().map(set -> new Observation(set, "NORMAL", 0)).toList();

        Standardizer standardizer = Standardizer.fit(observations);

        int spi = IndicatorCode.SPI.ordinal();
        assertThat(standardizer.means()[spi]).isCloseTo(0.0, within(1e-12));
        assertThat(standardizer.standardDeviations()[spi]).isCloseTo(Math.sqrt(0.08), within(1e-12));
        assertThat(standardizer.imputedCounts()[spi]).isEqualTo(1);
        assertThat(standardizer.z(observations.get(2))[spi]).isZero();
        assertThat(standardizer.z(observations.get(0))[spi]).isCloseTo(0.2 / Math.sqrt(0.08), within(1e-12));
    }

    private static IndicatorSet withSpi(IndicatorSet set, Double spi) {
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(set.values());
        values.put(IndicatorCode.SPI, spi == null
                ? new IndicatorValue(IndicatorCode.SPI, null, IndicatorStatus.UNKNOWN, List.of("Test"), null)
                : new IndicatorValue(IndicatorCode.SPI, spi, IndicatorStatus.OK, List.of(), null));
        return new IndicatorSet(set.projectId(), set.week(), values);
    }
}
