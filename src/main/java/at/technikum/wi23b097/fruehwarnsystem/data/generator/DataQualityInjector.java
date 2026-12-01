package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;

import java.util.Arrays;
import java.util.List;

/**
 * Baut gezielt Datenfehler in die exportierten Tabellen ein und protokolliert sie in {@value #FILE_NAME}.
 * <p>
 * Umsetzung TA-03 / TA-11: Die Fehler dienen dazu, die Datenqualitätsprüfung zu testen. Alle Arten sind so
 * gewählt, dass die Prüfung sie erkennen muss:
 * <ul>
 *     <li>{@code MISSING}: Messwert gelöscht (Wochenstände und Rollenkapazitäten) → „ersetzt“ / „unbekannt“.</li>
 *     <li>{@code OUTLIER_PROGRESS}: Fertigstellungsgrad über 1 → ungültig.</li>
 *     <li>{@code OUTLIER_NEGATIVE_DEFECTS}: negative Anzahl offener Fehler → ungültig.</li>
 *     <li>{@code OUTLIER_COST_DROP}: kumulierte Kosten auf ein Zehntel (Tippfehler) → unplausibel, verworfen.
 *     Wird nur eingebaut, wenn der Vorwoche-Wert desselben Projekts unverändert ist, damit es einen
 *     Vergleichswert gibt.</li>
 * </ul>
 * Ausreißer werden nie in die erste Woche eines Projekts und nie in eine bereits veränderte Zelle eingebaut. Die
 * Spalte des Risikoregisters ist kein Messwert und bleibt unverändert (ihre Lücken erzeugt der Generator selbst).
 */
final class DataQualityInjector {

    static final String FILE_NAME = "injected_errors.csv";

    static final List<String> COLUMNS = List.of("file", "key", "week", "column", "kind", "originalValue", "writtenValue");

    private static final List<String> OUTLIER_KINDS =
            List.of("OUTLIER_PROGRESS", "OUTLIER_NEGATIVE_DEFECTS", "OUTLIER_COST_DROP");

    private DataQualityInjector() {
    }

    /** Baut die Datenfehler ein; fehlende Werte, Ausreißer und Kapazitätslücken haben je einen eigenen Zufallsstrom. */
    static CsvTable inject(CsvTable snapshots, CsvTable capacities, GeneratorSettings settings, long datasetSeed) {
        RandomSource missingRandom = RandomSource.derived(datasetSeed, RandomStream.MISSING_VALUES, 0);
        RandomSource outlierRandom = RandomSource.derived(datasetSeed, RandomStream.OUTLIERS, 0);
        RandomSource capacityRandom = RandomSource.derived(datasetSeed, RandomStream.CAPACITY_GAPS, 0);
        CsvTable log = new CsvTable(FILE_NAME, COLUMNS);
        boolean[][] modified = new boolean[snapshots.rows().size()][snapshots.header().size()];
        int[] valueColumns = Arrays.stream(SnapshotField.values())
                .mapToInt(field -> snapshots.column(field.getColumn())).toArray();

        for (int r = 0; r < snapshots.rows().size(); r++) {
            String[] row = snapshots.rows().get(r);
            for (int c : valueColumns) {
                if (missingRandom.chance(settings.missingValueRate())) {
                    log.add(snapshots.fileName(), row[0], row[1], snapshots.header().get(c), "MISSING", row[c], "");
                    row[c] = "";
                    modified[r][c] = true;
                }
            }
        }
        for (int r = 1; r < snapshots.rows().size(); r++) {
            if (outlierRandom.chance(settings.outlierRate())) {
                injectOutlier(snapshots, r, outlierRandom.pick(OUTLIER_KINDS), modified, log);
            }
        }

        int hoursColumn = capacities.column("availableHours");
        for (String[] row : capacities.rows()) {
            if (capacityRandom.chance(settings.missingValueRate())) {
                log.add(capacities.fileName(), row[0], row[1], "availableHours", "MISSING", row[hoursColumn], "");
                row[hoursColumn] = "";
            }
        }
        return log;
    }

    private static void injectOutlier(CsvTable snapshots, int r, String kind, boolean[][] modified, CsvTable log) {
        String[] row = snapshots.rows().get(r);
        String[] previous = snapshots.rows().get(r - 1);
        boolean sameProject = previous[0].equals(row[0]);
        if (!sameProject) {
            return;
        }
        int c = switch (kind) {
            case "OUTLIER_PROGRESS" -> snapshots.column(SnapshotField.ACTUAL_PROGRESS.getColumn());
            case "OUTLIER_NEGATIVE_DEFECTS" -> snapshots.column(SnapshotField.OPEN_DEFECTS.getColumn());
            default -> snapshots.column(SnapshotField.ACTUAL_COST.getColumn());
        };
        if (modified[r][c] || (kind.equals("OUTLIER_COST_DROP") && modified[r - 1][c])) {
            return;
        }
        double original = Double.parseDouble(row[c]);
        double written = switch (kind) {
            case "OUTLIER_PROGRESS" -> original + 1.5;
            case "OUTLIER_NEGATIVE_DEFECTS" -> -Math.max(1, original);
            default -> Math.round(original / 10);
        };
        log.add(snapshots.fileName(), row[0], row[1], snapshots.header().get(c), kind, row[c],
                DatasetExporter.number(written));
        row[c] = DatasetExporter.number(written);
        modified[r][c] = true;
    }
}
