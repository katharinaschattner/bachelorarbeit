package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.FactorRow;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.HistoryPoint;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Chart.js-Konfiguration für Score-Verlauf und Risikopunkte (FA-05, FA-10). */
class ChartConfigsTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void labelsAreWrappedAtWordBoundariesWithoutLosingText() {
        assertThat(ChartConfigs.wrap("Budget schneller verbraucht als Fortschritt", 24))
                .containsExactly("Budget schneller", "verbraucht als", "Fortschritt");
        assertThat(ChartConfigs.wrap("Terminverzug", 24)).containsExactly("Terminverzug");
    }

    @Test
    void scoreHistoryHasThresholdLinesAndMarkersAtAlertAndTrendWeeks() {
        List<HistoryPoint> history = List.of(
                new HistoryPoint(1, 20, WarningLevel.GREEN, false, null, ManualRiskRating.LOW),
                new HistoryPoint(2, 45.04, WarningLevel.YELLOW, false, WarningLevel.YELLOW, null),
                new HistoryPoint(3, 75, WarningLevel.RED, true, null, ManualRiskRating.HIGH));

        JsonNode config = JSON.readTree(ChartConfigs.scoreHistory(history,
                new WeekCalendar(LocalDate.of(2026, 1, 5)), 40, 70));

        assertThat(config.get("type").asString()).isEqualTo("line");
        assertThat(config.at("/data/labels/0").asString()).isEqualTo("KW 2/2026");
        JsonNode datasets = config.at("/data/datasets");
        assertThat(datasets.get(0).get("data").get(1).asDouble()).isEqualTo(45.0);
        assertThat(datasets.get(1).get("data").get(0).asDouble()).isEqualTo(40.0);
        assertThat(datasets.get(2).get("data").get(2).asDouble()).isEqualTo(70.0);
        assertThat(datasets.get(3).get("pointStyle").asString()).isEqualTo("triangle");
        assertThat(datasets.get(3).get("data").get(0).isNull()).isTrue();
        assertThat(datasets.get(3).get("data").get(1).asDouble()).isEqualTo(45.0);
        assertThat(datasets.get(4).get("pointStyle").asString()).isEqualTo("rectRot");
        assertThat(datasets.get(4).get("data").get(2).asDouble()).isEqualTo(75.0);
        assertThat(config.at("/options/scales/y/max").asInt()).isEqualTo(100);
        JsonNode register = datasets.get(5);
        assertThat(register.get("label").asString()).contains("Risikoregister").contains("niedrig = 20")
                .contains("nicht gepflegt");
        assertThat(register.get("data").get(0).asDouble()).isEqualTo(20.0);
        assertThat(register.get("data").get(1).isNull()).isTrue();
        assertThat(register.get("data").get(2).asDouble()).isEqualTo(85.0);
    }

    @Test
    void riskPointBarsShowDirectionInLabelAndSignNotOnlyColour() {
        List<FactorRow> factors = List.of(
                new FactorRow(IndicatorCode.BURN, "Budget schneller verbraucht als Fortschritt", "+0,15", 12.34, 1, "erhöht das Risiko", "ok", "", true),
                new FactorRow(IndicatorCode.CPI, "Kostenleistung", "1,10", -3.0, -0.5, "senkt das Risiko", "ok", "", true));

        JsonNode config = JSON.readTree(ChartConfigs.riskPoints(factors));

        assertThat(config.at("/options/indexAxis").asString()).isEqualTo("y");
        assertThat(config.at("/options/scales/y/ticks/autoSkip").asBoolean(true)).isFalse();
        assertThat(config.at("/data/labels/0/0").asString()).isEqualTo("▲ erhöht:");
        assertThat(config.at("/data/labels/0/1").asString()).isEqualTo("Budget schneller");
        assertThat(config.at("/data/labels/0/2").asString()).isEqualTo("verbraucht als");
        assertThat(config.at("/data/labels/1/0").asString()).isEqualTo("▼ senkt:");
        assertThat(config.at("/data/datasets/0/data/0").asDouble()).isEqualTo(12.3);
        assertThat(config.at("/data/datasets/0/data/1").asDouble()).isEqualTo(-3.0);
        assertThat(config.at("/data/datasets/0/backgroundColor/0").asString()).isNotEqualTo(
                config.at("/data/datasets/0/backgroundColor/1").asString());
    }
}
