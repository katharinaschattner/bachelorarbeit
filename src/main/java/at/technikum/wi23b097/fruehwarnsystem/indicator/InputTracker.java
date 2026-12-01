package at.technikum.wi23b097.fruehwarnsystem.indicator;

import at.technikum.wi23b097.fruehwarnsystem.domain.DataQualityFlag;
import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Liest die Eingangswerte eines Indikators und sammelt dabei deren Datenqualitätsstatus.
 * <p>
 * Umsetzung TA-03 und FA-21: Ist ein verwendeter Wert unbekannt, wird der Indikator unbekannt (nie 0 oder
 * „unauffällig“). Ist ein Wert ersetzt (fehlend, ungültig oder unplausibel), wird das am Indikator vermerkt.
 */
final class InputTracker {

    private IndicatorStatus status = IndicatorStatus.OK;
    private final Set<String> notes = new LinkedHashSet<>();

    /** Liest einen Messwert; {@code null} bedeutet unbekannt und macht den Indikator unbekannt. */
    Double value(WeeklySnapshot snapshot, SnapshotField field) {
        Double value = snapshot.getValue(field);
        String where = field.getLabel() + " in Woche " + snapshot.getWeek();
        if (value == null) {
            markUnknown(where + " unbekannt");
        } else if (snapshot.hasFlag(field, QualityIssueType.REPLACED)) {
            markReplaced(where + " ersetzt: " + reason(snapshot, field));
        }
        return value;
    }

    /** Begründung aus dem Datenqualitätsbefund (Grund und ggf. ursprünglicher Wert). */
    private static String reason(WeeklySnapshot snapshot, SnapshotField field) {
        return snapshot.getQualityFlags().stream()
                .filter(flag -> flag.getField() == field)
                .map(DataQualityFlag::getMessage)
                .findFirst().orElse("letzter bekannter Wert fortgeschrieben");
    }

    void markUnknown(String note) {
        status = IndicatorStatus.UNKNOWN;
        notes.add(note);
    }

    /** Am Projektanfang noch nicht berechenbar; keine Datenlücke. */
    void markInsufficientHistory(String note) {
        if (status != IndicatorStatus.UNKNOWN) {
            status = IndicatorStatus.INSUFFICIENT_HISTORY;
        }
        notes.add(note);
    }

    void markReplaced(String note) {
        if (status == IndicatorStatus.OK) {
            status = IndicatorStatus.REPLACED;
        }
        notes.add(note);
    }

    void note(String note) {
        notes.add(note);
    }

    /** Übernimmt Status und Hinweise eines bereits bewerteten Teilergebnisses (z. B. Rollenauslastung). */
    void include(IndicatorStatus otherStatus, Iterable<String> otherNotes) {
        if (otherStatus == IndicatorStatus.UNKNOWN) {
            status = IndicatorStatus.UNKNOWN;
        } else if (otherStatus == IndicatorStatus.REPLACED && status == IndicatorStatus.OK) {
            status = IndicatorStatus.REPLACED;
        }
        otherNotes.forEach(notes::add);
    }

    /** {@code true}, wenn es keinen Wert geben kann (unbekannt oder zu wenig Historie). */
    boolean hasNoValue() {
        return status == IndicatorStatus.UNKNOWN || status == IndicatorStatus.INSUFFICIENT_HISTORY;
    }

    boolean isUnknown() {
        return status == IndicatorStatus.UNKNOWN;
    }

    IndicatorValue result(IndicatorCode code, Double value) {
        return result(code, value, null);
    }

    /** Ergebnis; ist der Indikator unbekannt oder noch nicht berechenbar, wird der Wert verworfen. */
    IndicatorValue result(IndicatorCode code, Double value, String detail) {
        if (value == null && !hasNoValue()) {
            throw new IllegalStateException("Kein Wert ohne Begründung für " + code);
        }
        Double result = hasNoValue() ? null : value;
        return new IndicatorValue(code, result, status, new ArrayList<>(notes), detail);
    }
}
