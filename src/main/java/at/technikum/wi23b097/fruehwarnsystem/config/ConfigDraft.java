package at.technikum.wi23b097.fruehwarnsystem.config;

import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Entwurf einer Konfiguration, wie er in der Oberfläche bearbeitet wird (noch nicht gespeichert).
 * <p>
 * Umsetzung FA-03, FA-05 und FA-07: Prüfung aller Eingaben mit verständlichen deutschen Meldungen
 * ({@link #validate()}). Werte können {@code null} sein, solange die Eingabe unvollständig ist.
 *
 * @param factors Gewichtsfaktor je Indikator (0–2 in Schritten von 0,1); fehlende Indikatoren gelten als 1,0
 */
public record ConfigDraft(Double yellowThreshold, Double redThreshold, Integer trendWeeks, Double trendMinIncrease,
                          Map<IndicatorCode, Double> factors) {

    public static final int MAX_TREND_WEEKS = 10;
    public static final double MAX_FACTOR = 2.0;
    public static final double FACTOR_STEP = 0.1;

    public ConfigDraft {
        factors = factors == null ? Map.of() : Map.copyOf(factors);
    }

    /** Standardwerte laut Konzept (Gelb ab 40, Rot ab 70, Trend 3 Wochen / 10 Punkte, alle Faktoren 1,0). */
    public static ConfigDraft defaults() {
        ConfigSettings settings = ConfigSettings.defaults();
        return new ConfigDraft(settings.yellowThreshold(), settings.redThreshold(), settings.trendWeeks(),
                settings.trendMinIncrease(), Map.of());
    }

    /** Werte einer gespeicherten Version (z. B. zum Wiederherstellen oder als Ausgangspunkt der Bearbeitung). */
    public static ConfigDraft of(ConfigVersion version) {
        return new ConfigDraft(version.getYellowThreshold(), version.getRedThreshold(), version.getTrendWeeks(),
                version.getTrendMinIncrease(), version.getWeightFactors());
    }

    /** Faktor eines Indikators (Standard 1,0). */
    public double factor(IndicatorCode code) {
        return factors.getOrDefault(code, 1.0);
    }

    /** Fehlermeldungen; leer, wenn der Entwurf gültig ist. */
    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        if (yellowThreshold == null || yellowThreshold < 0 || yellowThreshold > 100) {
            errors.add("Die Schwelle Gelb muss zwischen 0 und 100 liegen.");
        }
        if (redThreshold == null || redThreshold < 0 || redThreshold > 100) {
            errors.add("Die Schwelle Rot muss zwischen 0 und 100 liegen.");
        }
        if (yellowThreshold != null && redThreshold != null && yellowThreshold >= redThreshold) {
            errors.add(String.format(Locale.GERMANY, "Die Schwelle Gelb (%s) muss kleiner sein als die Schwelle Rot (%s).",
                    format(yellowThreshold), format(redThreshold)));
        }
        if (trendWeeks == null || trendWeeks < 1 || trendWeeks > MAX_TREND_WEEKS) {
            errors.add("Die Trend-Regel braucht 1 bis " + MAX_TREND_WEEKS + " Wochen in Folge.");
        }
        if (trendMinIncrease == null || trendMinIncrease < 0 || trendMinIncrease > 100) {
            errors.add("Der Mindestanstieg der Trend-Regel muss zwischen 0 und 100 Punkten liegen.");
        }
        for (Map.Entry<IndicatorCode, Double> entry : factors.entrySet()) {
            String name = entry.getKey().getName();
            Double factor = entry.getValue();
            if (factor == null || factor < 0 || factor > MAX_FACTOR) {
                errors.add("Der Gewichtsfaktor für „" + name + "“ muss zwischen 0 und 2 liegen.");
            } else if (Math.abs(factor / FACTOR_STEP - Math.round(factor / FACTOR_STEP)) > 1e-9) {
                errors.add("Der Gewichtsfaktor für „" + name + "“ muss in Schritten von 0,1 angegeben werden.");
            }
        }
        return errors;
    }

    /** Alle Faktoren (fehlende = 1,0), gerundet auf eine Nachkommastelle. */
    Map<IndicatorCode, Double> completeFactors() {
        Map<IndicatorCode, Double> complete = new EnumMap<>(IndicatorCode.class);
        for (IndicatorCode code : IndicatorCode.values()) {
            complete.put(code, Math.round(factor(code) * 10) / 10.0);
        }
        return complete;
    }

    static String format(double value) {
        return String.format(Locale.GERMANY, value == Math.rint(value) ? "%.0f" : "%.1f", value);
    }
}
