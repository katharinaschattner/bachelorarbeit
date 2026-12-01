package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.FactorRow;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.HistoryPoint;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Erzeugt die Konfiguration (JSON) der Chart.js-Diagramme der Projektdetailansicht.
 * <p>
 * Umsetzung FA-05 (Score-Verlauf mit Schwellen, Alert- und Trend-Markierung) und FA-08/FA-10 (Balkendiagramm der
 * Risikopunkte), FA-17 (Eintrag im Risikoregister als Stufenlinie) und TA-04 (gelernte Gewichte des Modells). Erhöhende und senkende Faktoren sind nicht nur über die Farbe unterscheidbar: Die Balken zeigen
 * in entgegengesetzte Richtungen und die Beschriftung beginnt mit „▲ erhöht“ bzw. „▼ senkt“. Markierungen im
 * Verlauf verwenden unterschiedliche Formen (Dreieck = Alert, Raute = Trend-Kennzeichen).
 */
public final class ChartConfigs {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    static final String COLOR_SCORE = "#1565c0";
    static final String COLOR_YELLOW = "#b28704";
    static final String COLOR_RED = "#c62828";
    static final String COLOR_TREND = "#6a1b9a";
    static final String COLOR_INCREASE = "#c62828";
    static final String COLOR_DECREASE = "#2e7d32";

    static final String COLOR_REGISTER = "#455a64";

    /** Darstellung der Register-Einschätzung als Stufenlinie im Verlauf (FA-17). */
    static final String REGISTER_LABEL =
            "Risikoregister (manuell): niedrig = 20, mittel = 55, hoch = 85; Lücke = nicht gepflegt";

    /** Höchstlänge einer Beschriftungszeile im Balkendiagramm (Zeichen). */
    static final int LABEL_LINE_LENGTH = 24;

    private ChartConfigs() {
    }

    /** Liniendiagramm des Risikowerts mit Schwellenlinien sowie Alert- und Trend-Markierungen. */
    public static String scoreHistory(List<HistoryPoint> history, WeekCalendar calendar, double yellowThreshold,
                                      double redThreshold) {
        List<String> labels = new ArrayList<>();
        List<Double> scores = new ArrayList<>();
        List<Double> alerts = new ArrayList<>();
        List<Double> trends = new ArrayList<>();
        List<Double> yellow = new ArrayList<>();
        List<Double> red = new ArrayList<>();
        List<Double> register = new ArrayList<>();
        for (HistoryPoint point : history) {
            register.add(point.manualRating() == null ? null : registerValue(point.manualRating()));
            labels.add(calendar.label(point.week()));
            scores.add(round(point.score()));
            alerts.add(point.alertLevel() == null ? null : round(point.score()));
            trends.add(point.trend() ? round(point.score()) : null);
            yellow.add(yellowThreshold);
            red.add(redThreshold);
        }
        List<Object> datasets = List.of(
                dataset("Risikowert", scores, COLOR_SCORE, Map.of("borderWidth", 2, "pointRadius", 3, "tension", 0.1)),
                dataset("Schwelle Gelb (" + format(yellowThreshold) + ")", yellow, COLOR_YELLOW,
                        Map.of("borderDash", List.of(6, 4), "pointRadius", 0, "borderWidth", 1)),
                dataset("Schwelle Rot (" + format(redThreshold) + ")", red, COLOR_RED,
                        Map.of("borderDash", List.of(2, 3), "pointRadius", 0, "borderWidth", 1)),
                dataset("Alert (Wechsel in höhere Stufe)", alerts, COLOR_RED,
                        Map.of("showLine", false, "pointStyle", "triangle", "pointRadius", 9, "pointBackgroundColor", COLOR_RED)),
                dataset("Trend-Kennzeichen", trends, COLOR_TREND,
                        Map.of("showLine", false, "pointStyle", "rectRot", "pointRadius", 7, "pointBackgroundColor", COLOR_TREND)),
                dataset(REGISTER_LABEL, register, COLOR_REGISTER,
                        Map.of("stepped", "middle", "borderWidth", 2, "pointStyle", "rect", "pointRadius", 4,
                                "borderDash", List.of(10, 3))));

        Map<String, Object> options = new LinkedHashMap<>();
        options.put("responsive", true);
        options.put("maintainAspectRatio", false);
        options.put("animation", false);
        options.put("scales", Map.of(
                "y", Map.of("min", 0, "max", 100, "title", Map.of("display", true, "text", "Risikowert")),
                "x", Map.of("title", Map.of("display", true, "text", "Kalenderwoche"))));
        options.put("plugins", Map.of("legend", Map.of("position", "bottom")));
        return chart("line", labels, datasets, options);
    }

    /** Waagrechtes Balkendiagramm der Risikopunkte der wichtigsten Faktoren (rechts erhöhend, links senkend). */
    public static String riskPoints(List<FactorRow> factors) {
        List<List<String>> labels = new ArrayList<>();
        List<Double> points = new ArrayList<>();
        List<String> colors = new ArrayList<>();
        for (FactorRow factor : factors) {
            boolean increases = factor.points() >= 0;
            List<String> lines = new ArrayList<>();
            lines.add(increases ? "▲ erhöht:" : "▼ senkt:");
            lines.addAll(wrap(factor.label(), LABEL_LINE_LENGTH));
            labels.add(lines);
            points.add(round(factor.points()));
            colors.add(increases ? COLOR_INCREASE : COLOR_DECREASE);
        }
        Map<String, Object> bars = new LinkedHashMap<>();
        bars.put("label", "Risikopunkte");
        bars.put("data", points);
        bars.put("backgroundColor", colors);
        bars.put("borderColor", "#212121");
        bars.put("borderWidth", 1);

        Map<String, Object> options = new LinkedHashMap<>();
        options.put("indexAxis", "y");
        options.put("responsive", true);
        options.put("maintainAspectRatio", false);
        options.put("animation", false);
        options.put("scales", Map.of(
                "x", Map.of("title", Map.of("display", true,
                        "text", "Risikopunkte (Beitrag zur Abweichung vom Basiswert)")),
                // Chart.js dünnt mehrzeilige Achsenbeschriftungen sonst automatisch aus
                "y", Map.of("ticks", Map.of("autoSkip", false))));
        options.put("plugins", Map.of("legend", Map.of("display", false)));
        return chart("bar", labels, List.of(bars), options);
    }

    /**
     * Waagrechtes Balkendiagramm der gelernten Gewichte („So arbeitet die KI“, TA-04). Ein negatives Gewicht wird mit
     * „▼“ beschriftet und andersfarbig gezeichnet, damit es nicht nur über die Farbe erkennbar ist.
     */
    public static String modelWeights(List<AiModelInfo.Weight> weights) {
        List<String> labels = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        List<String> colors = new ArrayList<>();
        for (AiModelInfo.Weight weight : weights) {
            boolean negative = weight.weight() < 0;
            labels.add(negative ? "▼ " + weight.name() + " (negativ)" : weight.name());
            values.add(Math.round(weight.weight() * 1000) / 1000.0);
            colors.add(negative ? COLOR_DECREASE : COLOR_SCORE);
        }
        Map<String, Object> bars = new LinkedHashMap<>();
        bars.put("label", "gelerntes Gewicht");
        bars.put("data", values);
        bars.put("backgroundColor", colors);
        bars.put("borderColor", "#212121");
        bars.put("borderWidth", 1);

        Map<String, Object> options = new LinkedHashMap<>();
        options.put("indexAxis", "y");
        options.put("responsive", true);
        options.put("maintainAspectRatio", false);
        options.put("animation", false);
        options.put("scales", Map.of(
                "x", Map.of("title", Map.of("display", true,
                        "text", "gelerntes Gewicht (je Standardabweichung des Indikators)")),
                "y", Map.of("ticks", Map.of("autoSkip", false))));
        options.put("plugins", Map.of("legend", Map.of("display", false)));
        return chart("bar", labels, List.of(bars), options);
    }

    /**
     * Bricht eine Beschriftung an Wortgrenzen um. Chart.js zeigt eine Liste als mehrzeilige Beschriftung an; so
     * bleibt jede Beschriftung vollständig sichtbar, auch das führende ▲/▼.
     */
    static List<String> wrap(String text, int maxLength) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && line.length() + 1 + word.length() > maxLength) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) {
                line.append(' ');
            }
            line.append(word);
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    private static Map<String, Object> dataset(String label, List<Double> data, String color, Map<String, Object> extra) {
        Map<String, Object> dataset = new LinkedHashMap<>();
        dataset.put("label", label);
        dataset.put("data", data);
        dataset.put("borderColor", color);
        dataset.put("backgroundColor", color);
        dataset.put("spanGaps", false);
        dataset.putAll(extra);
        return dataset;
    }

    private static String chart(String type, List<?> labels, List<?> datasets, Map<String, Object> options) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("type", type);
        config.put("data", Map.of("labels", labels, "datasets", datasets));
        config.put("options", options);
        return JSON.writeValueAsString(config);
    }

    /** Höhe der Stufenlinie für eine Register-Einschätzung (nur zur Darstellung, kein Risikowert). */
    static double registerValue(ManualRiskRating rating) {
        return switch (rating) {
            case LOW -> 20;
            case MEDIUM -> 55;
            case HIGH -> 85;
        };
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private static String format(double value) {
        return String.format(Locale.GERMANY, "%.0f", value);
    }
}
