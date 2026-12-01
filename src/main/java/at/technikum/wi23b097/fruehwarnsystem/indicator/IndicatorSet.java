package at.technikum.wi23b097.fruehwarnsystem.indicator;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Alle Frühindikatoren eines Projekts in einer Woche.
 * <p>
 * Umsetzung FA-02 und TA-03 (Grundlage der Datenqualitätswarnung: {@link #hasUnknown()}; „zu wenig Historie“
 * am Projektanfang zählt nicht als Datenlücke).
 */
public record IndicatorSet(String projectId, int week, Map<IndicatorCode, IndicatorValue> values) {

    public IndicatorSet {
        values = Collections.unmodifiableMap(new EnumMap<>(values));
    }

    public IndicatorValue get(IndicatorCode code) {
        return values.get(code);
    }

    /** {@code true}, wenn mindestens ein Indikator wegen einer Datenlücke unbekannt ist. */
    public boolean hasUnknown() {
        return values.values().stream().anyMatch(IndicatorValue::isUnknown);
    }

    /** {@code true}, wenn mindestens ein Indikator am Projektanfang noch nicht berechenbar ist. */
    public boolean hasInsufficientHistory() {
        return values.values().stream().anyMatch(value -> value.status() == IndicatorStatus.INSUFFICIENT_HISTORY);
    }

    /** {@code true}, wenn mindestens ein Indikator auf ersetzten Werten beruht. */
    public boolean hasReplaced() {
        return values.values().stream().anyMatch(value -> value.status() == IndicatorStatus.REPLACED);
    }
}
