package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Verständliche Anzeige von Risikowert und Rohwerten (FA-10). */
class ScoreFormatTest {

    @Test
    void scoresNeverShowAsZeroOrHundred() {
        assertThat(ScoreFormat.text(99.6)).isEqualTo("> 99");
        assertThat(ScoreFormat.text(99.0)).isEqualTo("99");
        assertThat(ScoreFormat.text(42.4)).isEqualTo("42");
        assertThat(ScoreFormat.text(0.4)).isEqualTo("< 1");
    }

    @Test
    void everyIndicatorHasAUnitOrReadableWording() {
        assertThat(ExplanationFormatter.formatValue(IndicatorCode.SPI, 0.93)).isEqualTo("0,93 (93 % des geplanten Fortschritts)");
        assertThat(ExplanationFormatter.formatValue(IndicatorCode.SPI_TREND, -0.019)).isEqualTo("-1,9 Prozentpunkte je Woche");
        assertThat(ExplanationFormatter.formatValue(IndicatorCode.CPI, 0.92)).isEqualTo("0,92 (Fortschrittswert 92 % der Kosten)");
        assertThat(ExplanationFormatter.formatValue(IndicatorCode.BURN, 0.04))
                .isEqualTo("+4,0 Prozentpunkte (Budgetverbrauch minus Fortschritt)");
        assertThat(ExplanationFormatter.formatValue(IndicatorCode.DEFECT_BACKLOG, 10.67)).isEqualTo("10,7-fach der Ausgangsbasis");
        assertThat(ExplanationFormatter.formatValue(IndicatorCode.DEFECT_NET, 18.7)).isEqualTo("+18,7 Fehler je Woche (netto)");
        assertThat(ExplanationFormatter.formatValue(IndicatorCode.SCOPE_CHANGE, 2)).isEqualTo("2 Änderungsanforderungen in 4 Wochen");
        assertThat(ExplanationFormatter.formatValue(IndicatorCode.ROLE_LOAD, 0.91)).isEqualTo("91 % Auslastung");
    }
}
