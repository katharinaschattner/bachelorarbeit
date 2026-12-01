package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;

import java.util.ArrayList;
import java.util.List;

/**
 * Behandlung fehlender Werte in einer wöchentlichen Zeitreihe (Konzept Abschnitt 3).
 * <p>
 * Umsetzung TA-03 und FA-21: Fehlende Werte werden <b>nicht</b> durch 0 ersetzt, sondern mit dem letzten
 * bekannten Wert fortgeschrieben und als „ersetzt“ markiert. Fehlt ein Wert länger als
 * {@value #MAX_CARRY_FORWARD_WEEKS} Wochen in Folge (oder gibt es keinen Vorwert), wird er als „unbekannt“
 * geführt ({@code null}).
 */
public final class MissingValueResolver {

    /** Maximale Anzahl aufeinanderfolgender Wochen, in denen ein Wert fortgeschrieben wird. */
    public static final int MAX_CARRY_FORWARD_WEEKS = 2;

    /**
     * Wert nach der Behandlung.
     *
     * @param value   Original- oder fortgeschriebener Wert; {@code null} = unbekannt
     * @param issue   {@code null} bei Originalwert, sonst {@link QualityIssueType#REPLACED} oder
     *                {@link QualityIssueType#UNKNOWN}
     * @param message Begründung für die Oberfläche (FA-21); {@code null} bei Originalwert
     */
    public record ResolvedValue(Double value, QualityIssueType issue, String message) {
    }

    private MissingValueResolver() {
    }

    /**
     * Behandelt eine lückenlose Wochenreihe.
     *
     * @param series    eingelesene Werte, ein Eintrag je Woche in aufsteigender Reihenfolge
     * @param firstWeek Wochennummer des ersten Eintrags (nur für Meldungen)
     */
    public static List<ResolvedValue> resolve(List<ParsedValue> series, int firstWeek) {
        List<ResolvedValue> result = new ArrayList<>(series.size());
        Double lastKnown = null;
        int lastKnownWeek = 0;
        int weeksMissing = 0;
        for (int i = 0; i < series.size(); i++) {
            ParsedValue parsed = series.get(i);
            int week = firstWeek + i;
            if (parsed.isPresent()) {
                lastKnown = parsed.value();
                lastKnownWeek = week;
                weeksMissing = 0;
                result.add(new ResolvedValue(parsed.value(), null, null));
                continue;
            }
            weeksMissing++;
            String reason = parsed.problem() != null ? parsed.problem() : "Wert fehlt";
            if (lastKnown == null) {
                result.add(new ResolvedValue(null, QualityIssueType.UNKNOWN,
                        reason + "; kein früherer Wert vorhanden – unbekannt"));
            } else if (weeksMissing > MAX_CARRY_FORWARD_WEEKS) {
                result.add(new ResolvedValue(null, QualityIssueType.UNKNOWN,
                        reason + "; seit " + weeksMissing + " Wochen kein gültiger Wert (mehr als "
                                + MAX_CARRY_FORWARD_WEEKS + ") – unbekannt"));
            } else {
                result.add(new ResolvedValue(lastKnown, QualityIssueType.REPLACED,
                        reason + "; letzter bekannter Wert aus Woche " + lastKnownWeek + " übernommen"));
            }
        }
        return result;
    }
}
