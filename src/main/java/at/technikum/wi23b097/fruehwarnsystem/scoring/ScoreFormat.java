package at.technikum.wi23b097.fruehwarnsystem.scoring;

import java.util.Locale;

/**
 * Anzeige des Risikowerts.
 * <p>
 * Umsetzung FA-10 (verständliche Darstellung): Die logistische Funktion erreicht 0 und 100 nie. Werte über 99
 * werden daher als „&gt; 99“ angezeigt, Werte unter 1 als „&lt; 1“, statt sie auf 100 bzw. 0 zu runden.
 * Gespeichert und gerechnet wird immer mit dem genauen Wert.
 */
public final class ScoreFormat {

    private ScoreFormat() {
    }

    public static String text(double score) {
        if (score > 99) {
            return "> 99";
        }
        if (score < 1) {
            return "< 1";
        }
        return String.format(Locale.GERMANY, "%.0f", score);
    }
}
