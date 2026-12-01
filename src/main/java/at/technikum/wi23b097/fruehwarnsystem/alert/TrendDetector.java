package at.technikum.wi23b097.fruehwarnsystem.alert;

import java.util.List;

/**
 * Trend-Kennzeichen: anhaltende Verschlechterung des Risikowerts (Konzept Abschnitt 6).
 * <p>
 * Umsetzung FA-05: Gesetzt, wenn der Score in den letzten {@code weeks} Wochen jeweils gegenüber der Vorwoche
 * gestiegen ist und insgesamt um mindestens {@code minIncrease} Punkte zugenommen hat – auch ohne Stufenwechsel.
 * Standard: 3 Anstiege in Folge (also 4 Werte) und mindestens 10 Punkte.
 */
public final class TrendDetector {

    private TrendDetector() {
    }

    /**
     * @param scores Scores eines Projekts in Wochenreihenfolge, der letzte ist die bewertete Woche
     */
    public static boolean isRising(List<Double> scores, int weeks, double minIncrease) {
        int last = scores.size() - 1;
        if (last < weeks) {
            return false;
        }
        for (int i = last - weeks + 1; i <= last; i++) {
            if (scores.get(i) <= scores.get(i - 1)) {
                return false;
            }
        }
        return scores.get(last) - scores.get(last - weeks) >= minIncrease;
    }
}
