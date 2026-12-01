package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.data.MissingValueResolver.ResolvedValue;
import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;
import at.technikum.wi23b097.fruehwarnsystem.domain.ValueKind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests zur Behandlung fehlender Werte (TA-03, FA-21). */
class MissingValueResolverTest {

    private static ParsedValue value(double v) {
        return new ParsedValue(v, null);
    }

    @Test
    void originalValuesRemainUnchangedAndUnflagged() {
        List<ResolvedValue> result = MissingValueResolver.resolve(List.of(value(1), value(2)), 1);

        assertThat(result).extracting(ResolvedValue::value).containsExactly(1.0, 2.0);
        assertThat(result).extracting(ResolvedValue::issue).containsOnlyNulls();
    }

    @Test
    void missingValueIsCarriedForwardAndMarkedReplacedNeverZero() {
        List<ResolvedValue> result = MissingValueResolver.resolve(
                List.of(value(5), ParsedValue.missing(), value(7)), 1);

        assertThat(result.get(1).value()).isEqualTo(5.0);
        assertThat(result.get(1).issue()).isEqualTo(QualityIssueType.REPLACED);
        assertThat(result.get(1).message()).contains("Woche 1");
        assertThat(result.get(2).issue()).isNull();
    }

    @Test
    void valueMissingLongerThanTwoWeeksBecomesUnknown() {
        List<ResolvedValue> result = MissingValueResolver.resolve(List.of(value(5),
                ParsedValue.missing(), ParsedValue.missing(), ParsedValue.missing(), value(9)), 10);

        assertThat(result).extracting(ResolvedValue::issue).containsExactly(
                null, QualityIssueType.REPLACED, QualityIssueType.REPLACED, QualityIssueType.UNKNOWN, null);
        assertThat(result.get(3).value()).isNull();
        assertThat(result.get(4).value()).isEqualTo(9.0);
    }

    @Test
    void missingFirstValueIsUnknownBecauseThereIsNoPreviousValue() {
        List<ResolvedValue> result = MissingValueResolver.resolve(List.of(ParsedValue.missing(), value(3)), 1);

        assertThat(result.get(0).value()).isNull();
        assertThat(result.get(0).issue()).isEqualTo(QualityIssueType.UNKNOWN);
    }

    @Test
    void reasonOfInvalidValueIsKeptInMessage() {
        List<ResolvedValue> result = MissingValueResolver.resolve(
                List.of(value(5), ParsedValue.parse("-3", ValueKind.AMOUNT)), 1);

        assertThat(result.get(1).issue()).isEqualTo(QualityIssueType.REPLACED);
        assertThat(result.get(1).message()).contains("ungültiger Wert „-3“");
    }
}
