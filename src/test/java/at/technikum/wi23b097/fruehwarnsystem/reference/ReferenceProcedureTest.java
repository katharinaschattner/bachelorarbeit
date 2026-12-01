package at.technikum.wi23b097.fruehwarnsystem.reference;

import at.technikum.wi23b097.fruehwarnsystem.domain.ReferenceLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorStatus;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Regelbasiertes Ampelverfahren (Konzept Abschnitt 8, TA-11, TA-03). */
class ReferenceProcedureTest {

    private static IndicatorSet set(Double spi, Double cpi, Double backlog) {
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
        for (IndicatorCode code : IndicatorCode.values()) {
            Double value = switch (code) {
                case SPI -> spi;
                case CPI -> cpi;
                case DEFECT_BACKLOG -> backlog;
                default -> 0.0;
            };
            values.put(code, value == null
                    ? new IndicatorValue(code, null, IndicatorStatus.UNKNOWN, List.of("Test"), null)
                    : new IndicatorValue(code, value, IndicatorStatus.OK, List.of(), null));
        }
        return new IndicatorSet("P1", 5, values);
    }

    @Test
    void classifiesByHardThresholds() {
        assertThat(ReferenceProcedure.classify(set(1.0, 1.0, 1.0))).isEqualTo(ReferenceLevel.GREEN);
        assertThat(ReferenceProcedure.classify(set(0.95, 0.95, 1.3))).isEqualTo(ReferenceLevel.GREEN);
        assertThat(ReferenceProcedure.classify(set(0.94, 1.0, 1.0))).isEqualTo(ReferenceLevel.YELLOW);
        assertThat(ReferenceProcedure.classify(set(1.0, 1.0, 1.31))).isEqualTo(ReferenceLevel.YELLOW);
        assertThat(ReferenceProcedure.classify(set(0.85, 0.85, 1.8))).isEqualTo(ReferenceLevel.YELLOW);
        assertThat(ReferenceProcedure.classify(set(1.0, 0.84, 1.0))).isEqualTo(ReferenceLevel.RED);
        assertThat(ReferenceProcedure.classify(set(1.0, 1.0, 1.81))).isEqualTo(ReferenceLevel.RED);
    }

    @Test
    void unknownValueIsNeverGreenButNotAssessable() {
        assertThat(ReferenceProcedure.classify(set(null, 1.0, 1.0))).isEqualTo(ReferenceLevel.NOT_ASSESSABLE);
        assertThat(ReferenceProcedure.classify(set(1.0, null, 1.0))).isEqualTo(ReferenceLevel.NOT_ASSESSABLE);
        assertThat(ReferenceProcedure.classify(set(1.0, 1.0, null))).isEqualTo(ReferenceLevel.NOT_ASSESSABLE);
        // Gelb durch einen bekannten Wert reicht nicht: der unbekannte könnte Rot auslösen
        assertThat(ReferenceProcedure.classify(set(0.9, null, 1.0))).isEqualTo(ReferenceLevel.NOT_ASSESSABLE);
    }

    @Test
    void knownValueTriggeringRedGivesRedEvenIfAnotherIsUnknown() {
        assertThat(ReferenceProcedure.classify(set(0.8, null, 1.0))).isEqualTo(ReferenceLevel.RED);
        assertThat(ReferenceProcedure.classify(set(null, null, 2.5))).isEqualTo(ReferenceLevel.RED);
    }
}
