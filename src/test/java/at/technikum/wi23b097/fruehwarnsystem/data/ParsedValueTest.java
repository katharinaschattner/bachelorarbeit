package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.ValueKind;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests zur Gültigkeitsprüfung einzelner Werte (TA-03). */
class ParsedValueTest {

    @Test
    void emptyCellIsMissingWithoutProblem() {
        ParsedValue parsed = ParsedValue.parse("  ", ValueKind.AMOUNT);

        assertThat(parsed.isPresent()).isFalse();
        assertThat(parsed.problem()).isNull();
    }

    @Test
    void zeroIsAValidValueAndNotTreatedAsMissing() {
        assertThat(ParsedValue.parse("0", ValueKind.COUNT).value()).isEqualTo(0.0);
    }

    @Test
    void nonNumericValueIsRejectedWithReason() {
        ParsedValue parsed = ParsedValue.parse("abc", ValueKind.AMOUNT);

        assertThat(parsed.isPresent()).isFalse();
        assertThat(parsed.problem()).contains("keine Zahl");
    }

    @Test
    void valuesOutsideRangeAreRejected() {
        assertThat(ParsedValue.parse("1.2", ValueKind.SHARE).isPresent()).isFalse();
        assertThat(ParsedValue.parse("-1", ValueKind.AMOUNT).isPresent()).isFalse();
        assertThat(ParsedValue.parse("2.5", ValueKind.COUNT).isPresent()).isFalse();
        assertThat(ParsedValue.parse("0", ValueKind.POSITIVE).isPresent()).isFalse();
        assertThat(ParsedValue.parse("NaN", ValueKind.AMOUNT).isPresent()).isFalse();
    }
}
