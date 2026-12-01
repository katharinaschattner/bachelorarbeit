package at.technikum.wi23b097.fruehwarnsystem.measure;

import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureStrategy;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;

/**
 * Ein Eintrag des Maßnahmenkatalogs ({@code massnahmenkatalog.json}).
 * <p>
 * Umsetzung FA-16 (Vorschläge zur Risikobehandlung, Entscheidung beim Menschen) und FA-07 (ohne Programmänderung
 * anpassbar).
 *
 * @param code      eindeutiger Katalogcode, z. B. „SPI-1“
 * @param indicator Indikator, zu dessen Treiber die Maßnahme passt
 * @param strategy  Strategie nach PMBOK
 * @param text      Beschreibung der Maßnahme
 * @param minLevel  Warnstufe, ab der die Maßnahme vorgeschlagen wird (Gelb oder Rot)
 * @param source    Quellenangabe, z. B. „PMI (2025, S. 196 f.)“, oder {@code null}, wenn keine angegeben ist
 */
public record MeasureCatalogEntry(String code, IndicatorCode indicator, MeasureStrategy strategy, String text,
                                  WarningLevel minLevel, String source) {

    /** {@code true}, wenn die Warnstufe die Mindeststufe des Eintrags erreicht. */
    public boolean appliesAt(WarningLevel level) {
        return level.ordinal() >= minLevel.ordinal();
    }
}
