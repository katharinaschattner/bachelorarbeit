package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sammelt Kennzahlen je Seed und fasst sie über alle Seeds zusammen (Mittelwert, Std, Min, Max).
 * <p>
 * Umsetzung TA-11 (Konzept Abschnitt 10: Auswertung über mehrere Seeds).
 */
public final class SeedMetrics {

    /**
     * Schlüssel einer Kennzahl.
     *
     * @param section Abschnitt (z. B. „H3“)
     * @param group   Zeile (z. B. Verfahren)
     * @param metric  Spalte (z. B. „Erkennungsrate“)
     */
    public record Key(String section, String group, String metric) {
    }

    private final Map<Key, List<Double>> values = new LinkedHashMap<>();

    public void add(String section, String group, String metric, double value) {
        values.computeIfAbsent(new Key(section, group, metric), key -> new ArrayList<>()).add(value);
    }

    public Map<Key, Stats.Summary> summaries() {
        Map<Key, Stats.Summary> result = new LinkedHashMap<>();
        values.forEach((key, list) -> result.put(key, Stats.summarize(list)));
        return result;
    }
}
