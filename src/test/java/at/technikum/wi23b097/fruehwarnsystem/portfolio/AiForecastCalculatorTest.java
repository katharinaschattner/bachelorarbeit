package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.IndicatorParameter;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorStatus;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.AiForecast.Driver;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.AiForecast.ForecastLevel;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskAssessment;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** KI-Prognose: Stufe, stärkste Treiber und Trendfortschreibung (TA-04, FA-10, FA-05). */
class AiForecastCalculatorTest {

    private static final ConfigVersion CONFIG = new ConfigVersion(Instant.EPOCH, "test", 40, 70, 3, 10, Map.of());

    /** Modell mit Gewicht 1 für alle Indikatoren, Mittelwert 0, Standardabweichung 1. */
    private static ModelVersion model() {
        ModelVersion model = new ModelVersion(Instant.EPOCH, "test", 42, 0.1, 10, 0.1, 4, 0.3);
        List<IndicatorParameter> parameters = new ArrayList<>();
        for (IndicatorCode code : IndicatorCode.values()) {
            parameters.add(new IndicatorParameter(code, 1.0, 0.0, 1.0, 0));
        }
        model.setModel(-1.0, parameters, 1, 1);
        return model;
    }

    /** Rohwerte je Indikator; nicht genannte Indikatoren sind neutral (risikoorientiert 0). */
    private static RiskAssessment risk(Map<IndicatorCode, Double> raw) {
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
        for (IndicatorCode code : IndicatorCode.values()) {
            double neutral = code == IndicatorCode.SPI || code == IndicatorCode.CPI ? 1.0 : 0.0;
            values.put(code, new IndicatorValue(code, raw.getOrDefault(code, neutral), IndicatorStatus.OK, List.of(),
                    null));
        }
        return RiskScorer.assess(model(), new IndicatorSet("P1", 5, values));
    }

    @Test
    void levelUsesTheThresholdsOfTheConfiguration() {
        assertThat(AiForecastCalculator.level(39.9, CONFIG)).isEqualTo(ForecastLevel.LOW);
        assertThat(AiForecastCalculator.level(40, CONFIG)).isEqualTo(ForecastLevel.ELEVATED);
        assertThat(AiForecastCalculator.level(69.9, CONFIG)).isEqualTo(ForecastLevel.ELEVATED);
        assertThat(AiForecastCalculator.level(70, CONFIG)).isEqualTo(ForecastLevel.HIGH);

        ConfigVersion stricter = new ConfigVersion(Instant.EPOCH, "test", 50, 80, 3, 10, Map.of());
        assertThat(AiForecastCalculator.level(75, stricter)).isEqualTo(ForecastLevel.ELEVATED);
    }

    @Test
    void sentenceNamesHorizonAndHasNoPercentage() {
        AiForecast forecast = new AiForecast(ForecastLevel.HIGH, 4, List.of(), null);

        assertThat(forecast.sentence()).isEqualTo("Hohes Risiko, in den nächsten 4 Wochen kritisch zu werden")
                .doesNotContain("%");
        assertThat(ForecastLevel.LOW.sentence(3)).isEqualTo("Geringes Risiko, in den nächsten 3 Wochen kritisch zu werden");
    }

    @Test
    void driversAreTheTwoStrongestRiskIncreasingFactors() {
        // BURN 0,6 > CPI 1 − 0,7 = 0,3 > DEFECT_NET 0,1; SPI 1,2 senkt das Risiko
        RiskAssessment risk = risk(Map.of(IndicatorCode.BURN, 0.6, IndicatorCode.CPI, 0.7,
                IndicatorCode.DEFECT_NET, 0.1, IndicatorCode.SPI, 1.2));

        List<Driver> drivers = AiForecastCalculator.drivers(risk);

        assertThat(drivers).extracting(Driver::label)
                .containsExactly(IndicatorCode.BURN.getRiskLabel(), IndicatorCode.CPI.getRiskLabel());
        assertThat(drivers).allSatisfy(driver -> assertThat(driver.points()).isPositive());
        assertThat(drivers.get(0).points()).isGreaterThan(drivers.get(1).points());
    }

    @Test
    void noDriversWhenNoFactorIncreasesTheRisk() {
        assertThat(AiForecastCalculator.drivers(risk(Map.of(IndicatorCode.SPI, 1.1, IndicatorCode.CPI, 1.2))))
                .isEmpty();
    }

    @Test
    void projectionOnlyWithTrendFlagAndBelowRed() {
        List<Double> rising = List.of(30.0, 40.0, 50.0, 60.0);

        assertThat(AiForecastCalculator.weeksToRed(rising, true, 70)).isEqualTo(1);
        assertThat(AiForecastCalculator.weeksToRed(rising, false, 70)).isNull();
        assertThat(AiForecastCalculator.weeksToRed(List.of(50.0, 60.0, 70.0), true, 70)).isNull();
        assertThat(AiForecastCalculator.weeksToRed(List.of(60.0, 65.0), true, 70)).isNull();
    }

    @Test
    void projectionRoundsUpAndStopsAfterEightWeeks() {
        // Steigung 7 je Woche: (70 − 54) / 7 = 2,3 → 3 Wochen
        assertThat(AiForecastCalculator.weeksToRed(List.of(40.0, 47.0, 54.0), true, 70)).isEqualTo(3);
        // Steigung 5: (70 − 40) / 5 = 6
        assertThat(AiForecastCalculator.weeksToRed(List.of(30.0, 35.0, 40.0), true, 70)).isEqualTo(6);
        // Steigung 2: 23 Wochen → nicht angezeigt
        assertThat(AiForecastCalculator.weeksToRed(List.of(20.0, 22.0, 24.0), true, 70)).isNull();
        // nur die letzten 3 Werte zählen; fallend → keine Fortschreibung
        assertThat(AiForecastCalculator.weeksToRed(List.of(10.0, 60.0, 50.0, 45.0), true, 70)).isNull();
    }

    @Test
    void slopeIsTheLeastSquaresSlope() {
        assertThat(AiForecastCalculator.slope(List.of(40.0, 47.0, 54.0))).isCloseTo(7, within(1e-12));
        assertThat(AiForecastCalculator.slope(List.of(40.0, 60.0, 50.0))).isCloseTo(5, within(1e-12));
    }

    @Test
    void forecastCombinesLevelDriversAndProjection() {
        RiskAssessment risk = risk(Map.of(IndicatorCode.BURN, 0.6));

        AiForecast forecast = AiForecastCalculator.forecast(risk, 54, CONFIG, 4, List.of(40.0, 47.0, 54.0), true);

        assertThat(forecast.level()).isEqualTo(ForecastLevel.ELEVATED);
        assertThat(forecast.horizonWeeks()).isEqualTo(4);
        assertThat(forecast.drivers()).extracting(Driver::label).containsExactly(IndicatorCode.BURN.getRiskLabel());
        assertThat(forecast.weeksToRed()).isEqualTo(3);
    }
}
