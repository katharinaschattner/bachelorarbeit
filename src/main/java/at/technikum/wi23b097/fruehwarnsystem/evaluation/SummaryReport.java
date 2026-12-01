package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.Scenario;
import at.technikum.wi23b097.fruehwarnsystem.evaluation.Detection.Method;
import at.technikum.wi23b097.fruehwarnsystem.evaluation.Detection.Timeline;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Erstellt {@code eval/zusammenfassung.md}: alle Kennzahlen als Tabellen (Mittelwert ± Std, Min–Max über die Seeds),
 * dazu die über alle Seeds gepoolte Aufschlüsselung nach Szenario und die Verteilung der Sparsamkeit.
 * <p>
 * Umsetzung TA-11. Die Datei enthält nur Ergebnisse und Definitionen; die Einordnung erfolgt in der Arbeit.
 */
final class SummaryReport {

    private SummaryReport() {
    }

    static String render(List<String> metadata, SeedMetrics metrics, Map<Method, List<Timeline>> pooled,
                         int[] sparsityCounts) {
        StringBuilder md = new StringBuilder("# Evaluation des Frühwarnsystems – Zusammenfassung\n\n");
        for (String line : metadata.subList(1, metadata.size())) {
            md.append("- ").append(line).append('\n');
        }
        md.append("""

                Zellen: Mittelwert ± Standardabweichung über die Seeds (Minimum–Maximum). Raten als Anteil (0–1).
                Ein einzelner Wert steht, wenn er in allen Seeds gleich ist (z. B. Stichprobengröße).
                „[n = …]“ steht, wenn eine Kennzahl nicht in jedem Seed berechenbar war (z. B. keine Erkennung).

                Definitionen:
                - Erkannt: erste Warnung strikt vor der kritischen Woche; Vorlaufzeit = kritische Woche − Woche der
                  ersten Warnung.
                - „ab Problembeginn“: wie oben, es zählen aber nur Warnungen ab der Woche, in der das Szenario beginnt
                  (triggerWeek). Frühere Warnungen können zufällig sein und gelten in dieser Variante nicht als
                  Erkennung.
                - Falschalarm: unauffälliges Testprojekt (ohne kritische Woche) mit mindestens einer Warnung.
                - „Betroffen, nicht kritisch“: Problemszenario ohne kritische Woche; weder Treffer noch Falschalarm.
                - Risikoregister: „nicht gepflegt“ ist keine Warnung. Ampel: „nicht bewertbar“ ist keine Warnung.
                - Stufenwechsel (H1 b): gestörte Wiederholung mit anderer Stufe als ohne Störung.

                """);

        Map<SeedMetrics.Key, Stats.Summary> summaries = metrics.summaries();
        int seeds = summaries.values().stream().mapToInt(Stats.Summary::n).max().orElse(0);
        Set<String> sections = new LinkedHashSet<>();
        summaries.keySet().forEach(key -> sections.add(key.section()));
        for (String section : sections) {
            md.append("## ").append(section).append("\n\n");
            Map<String, Map<String, Stats.Summary>> table = new LinkedHashMap<>();
            Set<String> columns = new LinkedHashSet<>();
            summaries.forEach((key, summary) -> {
                if (key.section().equals(section)) {
                    table.computeIfAbsent(key.group(), group -> new LinkedHashMap<>()).put(key.metric(), summary);
                    columns.add(key.metric());
                }
            });
            List<String> header = new ArrayList<>(List.of(""));
            header.addAll(columns);
            List<List<String>> rows = new ArrayList<>();
            table.forEach((group, cells) -> {
                List<String> row = new ArrayList<>(List.of(group));
                // Die Laufzeit wird einmal gemessen (nicht je Seed): kein Hinweis auf fehlende Seeds
                int expected = section.equals(EvaluationService.TA08) ? 0 : seeds;
                columns.forEach(column -> row.add(cell(cells.get(column), expected)));
                rows.add(row);
            });
            appendTable(md, header, rows);
        }

        md.append("## H3 nach Szenario (gepoolt über alle Seeds)\n\n");
        scenarioTable(md, pooled, "Erkennungsrate (erkannt / Problemfälle)", result -> result.problemCases() == 0
                ? "–" : format(result.detectionRate()) + " (" + result.detected() + "/" + result.problemCases() + ")");
        scenarioTable(md, pooled, "Erkennungsrate ab Problembeginn (erkannt / Problemfälle)",
                result -> result.problemCases() == 0 ? "–" : format(result.detectionRateFromTrigger()) + " ("
                        + result.detectedFromTrigger() + "/" + result.problemCases() + ")");
        scenarioTable(md, pooled, "Mittlere Vorlaufzeit der erkannten Problemfälle (Wochen)",
                result -> format(result.meanLeadTime()));
        scenarioTable(md, pooled, "Mittlere Vorlaufzeit ab Problembeginn (Wochen)",
                result -> format(result.meanLeadTimeFromTrigger()));
        scenarioTable(md, pooled, "Anteil gewarnter Projekte ohne kritische Woche (unauffällig = Falschalarmrate)",
                result -> {
                    int projects = result.normalProjects() + result.affectedProjects();
                    int warned = result.falseAlarms() + result.affectedWarned();
                    return projects == 0 ? "–" : format((double) warned / projects) + " (" + warned + "/" + projects
                            + ")";
                });

        md.append("## H2 Verteilung der Sparsamkeit (gepoolt über alle Seeds)\n\n");
        int total = Arrays.stream(sparsityCounts).sum();
        List<List<String>> rows = new ArrayList<>();
        for (int k = 0; k < sparsityCounts.length; k++) {
            if (sparsityCounts[k] > 0) {
                rows.add(List.of(String.valueOf(k), String.valueOf(sparsityCounts[k]),
                        format((double) sparsityCounts[k] / total)));
            }
        }
        appendTable(md, List.of("Faktoren für 80 % der |Beiträge|", "Beobachtungen", "Anteil"), rows);
        return md.toString();
    }

    private static void scenarioTable(StringBuilder md, Map<Method, List<Timeline>> pooled, String title,
                                      Function<Detection.Result, String> cell) {
        md.append("**").append(title).append("**\n\n");
        List<String> header = new ArrayList<>(List.of("Szenario"));
        pooled.keySet().forEach(method -> header.add(method.label()));
        List<List<String>> rows = new ArrayList<>();
        for (Scenario scenario : Scenario.values()) {
            List<String> row = new ArrayList<>(List.of(scenario.getLabel()));
            pooled.forEach((method, timelines) -> row.add(cell.apply(Detection.evaluate(timelines.stream()
                    .filter(timeline -> timeline.scenario() == scenario).toList()))));
            rows.add(row);
        }
        appendTable(md, header, rows);
    }

    private static void appendTable(StringBuilder md, List<String> header, List<List<String>> rows) {
        md.append("| ").append(join(header)).append(" |\n|");
        header.forEach(column -> md.append("---|"));
        md.append('\n');
        for (List<String> row : rows) {
            md.append("| ").append(join(row)).append(" |\n");
        }
        md.append('\n');
    }

    /** Zellen verbinden; senkrechte Striche im Text (z. B. |Beiträge|) maskieren, sonst zerfällt die Tabelle. */
    private static String join(List<String> cells) {
        return String.join(" | ", cells.stream().map(cell -> cell.replace("|", "\\|")).toList());
    }

    static String cell(Stats.Summary summary, int seeds) {
        if (summary == null || summary.n() == 0) {
            return "–";
        }
        // Gleiche Werte in allen Seeds (z. B. Stichprobengröße) oder eine einzelne Messung: nur der Wert
        String text = summary.min() == summary.max() ? format(summary.mean())
                : format(summary.mean()) + " ± " + format(summary.standardDeviation()) + " ("
                + format(summary.min()) + "–" + format(summary.max()) + ")";
        return summary.n() < seeds ? text + " [n = " + summary.n() + "]" : text;
    }

    /** Deutsche Schreibweise: 3 Nachkommastellen, sehr kleine Werte wissenschaftlich, ganze Zahlen ohne Komma. */
    static String format(double value) {
        if (Double.isNaN(value)) {
            return "–";
        }
        if (value == 0) {
            return "0";
        }
        if (Math.abs(value) < 0.001) {
            return String.format(Locale.GERMAN, "%.1e", value);
        }
        if (value == Math.rint(value) && Math.abs(value) < 1e6) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.GERMAN, Math.abs(value) >= 100 ? "%.1f" : "%.3f", value);
    }
}
