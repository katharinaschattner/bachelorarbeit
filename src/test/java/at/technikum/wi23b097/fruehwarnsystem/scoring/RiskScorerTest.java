package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.domain.IndicatorParameter;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorStatus;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Bewertung und Erklärung mit einem kleinen, von Hand gesetzten Modell (FA-08, FA-10, TA-03, TA-04). */
class RiskScorerTest {

    /** Modell: b0 = −1; SPI w = 2 (Mittel 0, sd 0,1), CPI w = 1 (Mittel 0, sd 0,1), übrige w = 0,5. */
    private static ModelVersion model() {
        ModelVersion model = new ModelVersion(Instant.EPOCH, "test", 42, 0.1, 10, 0.01, 4, 0.3);
        List<IndicatorParameter> parameters = new ArrayList<>();
        for (IndicatorCode code : IndicatorCode.values()) {
            double weight = switch (code) {
                case SPI -> 2.0;
                case CPI -> 1.0;
                default -> 0.5;
            };
            parameters.add(new IndicatorParameter(code, weight, 0.0, 0.1, 0));
        }
        model.setModel(-1.0, parameters, 1, 1);
        return model;
    }

    /** Alle Indikatoren mit risikoorientiertem Wert 0 außer den angegebenen. */
    private static IndicatorSet set(Map<IndicatorCode, IndicatorValue> overrides) {
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
        for (IndicatorCode code : IndicatorCode.values()) {
            double neutral = switch (code) {
                case SPI, CPI -> 1.0;
                default -> 0.0;
            };
            values.put(code, new IndicatorValue(code, neutral, IndicatorStatus.OK, List.of(), null));
        }
        values.putAll(overrides);
        return new IndicatorSet("P1", 7, values);
    }

    private static IndicatorValue value(IndicatorCode code, double raw) {
        return new IndicatorValue(code, raw, IndicatorStatus.OK, List.of(), null);
    }

    @Test
    void contributionIsWeightTimesZAndSumsExactlyToLogit() {
        // SPI 0,8 → risikoorientiert 0,2 → z = 2 → Beitrag 4; CPI 1,1 → −0,1 → z = −1 → Beitrag −1
        RiskAssessment assessment = RiskScorer.assess(model(), set(Map.of(
                IndicatorCode.SPI, value(IndicatorCode.SPI, 0.8),
                IndicatorCode.CPI, value(IndicatorCode.CPI, 1.1))));

        FactorContribution spi = assessment.contributions().get(IndicatorCode.SPI.ordinal());
        assertThat(spi.z()).isCloseTo(2.0, within(1e-12));
        assertThat(spi.contribution()).isCloseTo(4.0, within(1e-12));
        assertThat(spi.direction()).isEqualTo(FactorContribution.Direction.INCREASES);
        assertThat(assessment.contributions().get(IndicatorCode.CPI.ordinal()).direction())
                .isEqualTo(FactorContribution.Direction.DECREASES);
        assertThat(assessment.logit()).isCloseTo(-1 + 4 - 1, within(1e-12));
        assertThat(assessment.score()).isCloseTo(100 * LogisticRegression.sigmoid(2), within(1e-12));
        assertThat(assessment.baseScore()).isCloseTo(100 * LogisticRegression.sigmoid(-1), within(1e-12));
        assertThat(assessment.uncertain()).isFalse();
    }

    @Test
    void riskPointsHaveTheSignOfTheContributionAndSumToScoreMinusBase() {
        // Beiträge SPI +4 und CPI −1 → Logit − b0 = 3; Punkte = cᵢ × (Score − Basiswert) / 3
        RiskAssessment assessment = RiskScorer.assess(model(), set(Map.of(
                IndicatorCode.SPI, value(IndicatorCode.SPI, 0.8),
                IndicatorCode.CPI, value(IndicatorCode.CPI, 1.1))));

        double deviation = assessment.score() - assessment.baseScore();
        FactorContribution spi = assessment.contributions().get(IndicatorCode.SPI.ordinal());
        FactorContribution cpi = assessment.contributions().get(IndicatorCode.CPI.ordinal());
        assertThat(spi.riskPoints()).isCloseTo(4.0 / 3 * deviation, within(1e-9));
        assertThat(cpi.riskPoints()).isCloseTo(-1.0 / 3 * deviation, within(1e-9)).isNegative();
        assertThat(assessment.contributions().stream().mapToDouble(FactorContribution::riskPoints).sum())
                .isCloseTo(deviation, within(1e-9));
        assertThat(assessment.explainedShare(assessment.topFactors(1))).isCloseTo(0.8, within(1e-12));
    }

    @Test
    void weightFactorScalesTheLearnedWeight() {
        IndicatorSet indicators = set(Map.of(IndicatorCode.SPI, value(IndicatorCode.SPI, 0.8)));

        FactorContribution plain = RiskScorer.assess(model(), indicators).contributions().get(IndicatorCode.SPI.ordinal());
        FactorContribution doubled = RiskScorer.assess(model(), Map.of(IndicatorCode.SPI, 2.0), indicators)
                .contributions().get(IndicatorCode.SPI.ordinal());

        assertThat(doubled.weight()).isCloseTo(2 * plain.weight(), within(1e-12));
        assertThat(doubled.contribution()).isCloseTo(2 * plain.contribution(), within(1e-12));
    }

    @Test
    void contributionsSumToLogitAlsoWithWeightFactorsAndExplanationShowsThem() {
        IndicatorSet indicators = set(Map.of(
                IndicatorCode.SPI, value(IndicatorCode.SPI, 0.8),
                IndicatorCode.CPI, value(IndicatorCode.CPI, 0.9),
                IndicatorCode.BURN, value(IndicatorCode.BURN, 0.2)));
        Map<IndicatorCode, Double> factors = Map.of(IndicatorCode.SPI, 0.5, IndicatorCode.CPI, 1.5,
                IndicatorCode.BURN, 0.0);

        RiskAssessment assessment = RiskScorer.assess(model(), factors, indicators);

        double sum = assessment.intercept()
                + assessment.contributions().stream().mapToDouble(FactorContribution::contribution).sum();
        assertThat(sum).isCloseTo(assessment.logit(), within(1e-9));
        FactorContribution burn = assessment.contributions().get(IndicatorCode.BURN.ordinal());
        assertThat(burn.switchedOff()).isTrue();
        assertThat(burn.contribution()).isZero();
        assertThat(assessment.uncertain()).isFalse();
        String text = ExplanationFormatter.format(assessment);
        assertThat(text).contains("Gewicht per Konfiguration auf 50 % reduziert")
                .contains("Gewicht per Konfiguration auf 150 % erhöht")
                .contains("Per Konfiguration ausgeschaltet (Gewichtsfaktor 0, ohne Beitrag): Budgetverbrauch vs. Fortschritt");
    }

    @Test
    void allRiskPointsAreZeroWhenLogitEqualsIntercept() {
        // SPI +4 und CPI −4 heben sich auf: Logit = b0
        RiskAssessment assessment = RiskScorer.assess(model(), set(Map.of(
                IndicatorCode.SPI, value(IndicatorCode.SPI, 0.8),
                IndicatorCode.CPI, value(IndicatorCode.CPI, 1.4))));

        assertThat(assessment.logit()).isEqualTo(assessment.intercept());
        assertThat(assessment.contributions()).allSatisfy(factor -> assertThat(factor.riskPoints()).isZero());
    }

    @Test
    void notAssessableIndicatorContributesZeroButMakesAssessmentUncertain() {
        IndicatorValue unknown = new IndicatorValue(IndicatorCode.CPI, null, IndicatorStatus.UNKNOWN,
                List.of("bisherige Kosten in Woche 7 unbekannt"), null);
        IndicatorValue noHistory = new IndicatorValue(IndicatorCode.SPI_TREND, null,
                IndicatorStatus.INSUFFICIENT_HISTORY, List.of("Terminentwicklung braucht mindestens 2 Wochen Verlauf"), null);

        RiskAssessment assessment = RiskScorer.assess(model(), set(Map.of(
                IndicatorCode.CPI, unknown, IndicatorCode.SPI_TREND, noHistory)));

        assertThat(assessment.contributions().get(IndicatorCode.CPI.ordinal()).contribution()).isZero();
        assertThat(assessment.uncertain()).isTrue();
        assertThat(assessment.dataQualityWarning()).isTrue();
        assertThat(assessment.notAssessable()).extracting(FactorContribution::code)
                .containsExactly(IndicatorCode.SPI_TREND, IndicatorCode.CPI);

        String text = ExplanationFormatter.format(assessment);
        assertThat(text).contains("Bewertung unsicher").contains("Nicht bewertbar")
                .contains("Kostenleistung – unbekannt").contains("Terminentwicklung – zu wenig Historie")
                .contains("bisherige Kosten in Woche 7 unbekannt");
    }

    @Test
    void insufficientHistoryAloneIsUncertainButNoDataQualityWarning() {
        IndicatorValue noHistory = new IndicatorValue(IndicatorCode.SPI_TREND, null,
                IndicatorStatus.INSUFFICIENT_HISTORY, List.of("zu wenig Historie"), null);

        RiskAssessment assessment = RiskScorer.assess(model(), set(Map.of(IndicatorCode.SPI_TREND, noHistory)));

        assertThat(assessment.uncertain()).isTrue();
        assertThat(assessment.dataQualityWarning()).isFalse();
    }

    @Test
    void explanationShowsAtMostFiveFactorsWithBusinessLabels() {
        Map<IndicatorCode, IndicatorValue> overrides = new EnumMap<>(IndicatorCode.class);
        overrides.put(IndicatorCode.SPI, value(IndicatorCode.SPI, 0.7));
        overrides.put(IndicatorCode.CPI, value(IndicatorCode.CPI, 0.9));
        overrides.put(IndicatorCode.BURN, value(IndicatorCode.BURN, 0.1));
        overrides.put(IndicatorCode.DEFECT_BACKLOG, value(IndicatorCode.DEFECT_BACKLOG, 0.2));
        overrides.put(IndicatorCode.DEFECT_NET, value(IndicatorCode.DEFECT_NET, 0.3));
        overrides.put(IndicatorCode.SCOPE_CHANGE, value(IndicatorCode.SCOPE_CHANGE, 0.4));
        overrides.put(IndicatorCode.ROLE_LOAD, value(IndicatorCode.ROLE_LOAD, 0.5));

        RiskAssessment assessment = RiskScorer.assess(model(), set(overrides));
        String text = ExplanationFormatter.format(assessment);

        assertThat(assessment.topFactors(5)).hasSize(5);
        assertThat(text).contains("Die 5 wichtigsten Einflussfaktoren erklären")
                .contains("Terminverzug – Terminleistung 0,70 (70 % des geplanten Fortschritts)")
                .contains("1. ").contains("5. ").doesNotContain("6. ");
    }
}
