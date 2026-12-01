package at.technikum.wi23b097.fruehwarnsystem.indicator;

import java.util.List;

/**
 * Wert eines Frühindikators für ein Projekt in einer Woche.
 * <p>
 * Umsetzung FA-02, TA-03 und FA-21: Neben dem Rohwert werden Status und Hinweise (ersetzte, unbekannte oder
 * unplausible Eingangswerte, verkürzte Zeitfenster) mitgeführt, damit sie in der Erklärung angezeigt werden
 * können.
 *
 * @param code   Indikator
 * @param value  Rohwert laut Konzept Abschnitt 4; {@code null} genau dann, wenn der Status UNKNOWN oder
 *               INSUFFICIENT_HISTORY ist
 * @param status Datenqualitätsstatus
 * @param notes  Hinweise in fachlicher Sprache (leer, wenn alles in Ordnung ist)
 * @param detail zusätzliche fachliche Angabe, z. B. die am stärksten ausgelastete Rolle; sonst {@code null}
 */
public record IndicatorValue(IndicatorCode code, Double value, IndicatorStatus status, List<String> notes,
                             String detail) {

    public IndicatorValue {
        notes = List.copyOf(notes);
        boolean withoutValue = status == IndicatorStatus.UNKNOWN || status == IndicatorStatus.INSUFFICIENT_HISTORY;
        if ((value == null) != withoutValue) {
            throw new IllegalArgumentException("Wert fehlt genau dann, wenn der Indikator unbekannt oder noch "
                    + "nicht berechenbar ist: " + code);
        }
    }

    /** Risikoorientierter Wert (höher = riskanter) oder {@code null}, wenn es keinen Wert gibt. */
    public Double riskValue() {
        return value == null ? null : code.toRisk(value);
    }

    /** Datenlücke: Grundlage der Datenqualitätswarnung (TA-03). */
    public boolean isUnknown() {
        return status == IndicatorStatus.UNKNOWN;
    }

    public boolean hasValue() {
        return value != null;
    }
}
