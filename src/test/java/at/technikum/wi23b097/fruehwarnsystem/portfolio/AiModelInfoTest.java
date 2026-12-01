package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.IndicatorParameter;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment.Partition;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.AiModelInfo.Weight;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Angaben zur Modellversion für „So arbeitet die KI“ und die Karte „KI-Prognose“ (TA-04, TA-05). */
class AiModelInfoTest {

    private static ModelVersion model() {
        ModelVersion model = new ModelVersion(Instant.parse("2026-10-26T23:16:22Z"), "data/generated/historical", 42,
                0.1, 3000, 0.1, 4, 0.3);
        List<IndicatorParameter> parameters = new ArrayList<>();
        for (IndicatorCode code : IndicatorCode.values()) {
            double weight = switch (code) {
                case BURN -> 0.58;
                case CPI -> 0.46;
                case SPI_TREND -> -0.1;
                default -> 0.1 + code.ordinal() / 100.0;
            };
            parameters.add(new IndicatorParameter(code, weight, 0.0, 1.0, 0));
        }
        model.setModel(-0.9, parameters, 7.7, 0.53);
        model.setAssignments(List.of(new ProjectAssignment("H001", "NORMAL", Partition.TRAINING),
                new ProjectAssignment("H002", "NORMAL", Partition.TRAINING),
                new ProjectAssignment("H003", "COST_OVERRUN", Partition.TRAINING),
                new ProjectAssignment("H004", "NORMAL", Partition.TEST)));
        model.setDataCounts(4858, 316, 2044, 148);
        model.setMetrics(0.904, 0.83, 0.25, 0.64, 0.63);
        return model;
    }

    @Test
    void readsAllValuesFromTheModelVersion() {
        AiModelInfo info = AiModelInfo.of(model());

        assertThat(info.trainingProjects()).isEqualTo(3);
        assertThat(info.testProjects()).isEqualTo(1);
        assertThat(info.totalProjects()).isEqualTo(4);
        assertThat(info.trainingObservations()).isEqualTo(4858);
        assertThat(info.testObservations()).isEqualTo(2044);
        assertThat(info.seed()).isEqualTo(42);
        assertThat(info.horizonWeeks()).isEqualTo(4);
        assertThat(info.auc()).isEqualTo(0.904);
        assertThat(info.l2Strength()).isEqualTo(0.1);
        assertThat(info.trainedAt()).isEqualTo(Instant.parse("2026-10-26T23:16:22Z"));
        assertThat(info.targetQuestion()).isEqualTo("Wird das Projekt in den nächsten 1–4 Wochen kritisch?");
        assertThat(info.forecastFootnote()).startsWith("Prognose eines Modells, das aus 3 abgeschlossenen Projekten "
                + "gelernt hat und an 1 weiteren geprüft wurde.");
    }

    @Test
    void weightsAreSortedDescendingWithGermanNames() {
        List<Weight> weights = AiModelInfo.of(model()).weights();

        assertThat(weights).hasSize(IndicatorCode.values().length);
        assertThat(weights.getFirst()).isEqualTo(new Weight(IndicatorCode.BURN, "Budgetverbrauch vs. Fortschritt", 0.58));
        assertThat(weights.getLast().code()).isEqualTo(IndicatorCode.SPI_TREND);
        assertThat(weights).extracting(Weight::weight).isSortedAccordingTo((a, b) -> Double.compare(b, a));
    }

    @Test
    void weightChartIsAHorizontalBarChartAndMarksNegativeWeights() {
        String chart = AiModelInfo.of(model()).weightChart();

        assertThat(chart).contains("\"type\":\"bar\"", "\"indexAxis\":\"y\"", "Kostenleistung", "0.58",
                "▼ Terminentwicklung (negativ)", "-0.1");
    }

    @Test
    void criticalDefinitionUsesTheThresholdsOfTheGroundTruth() {
        assertThat(AiModelInfo.criticalDefinition()).contains("Terminleistung unter 0,80", "Kostenleistung unter 0,80",
                "Fehlerrückstau über 2,0");
    }
}
