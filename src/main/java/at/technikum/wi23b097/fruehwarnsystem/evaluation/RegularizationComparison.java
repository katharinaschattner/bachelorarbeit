package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.data.CsvDatasetReader;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GroundTruth;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCalculator;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelSettings;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelTrainer;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Vergleich der L2-Stärken 0 / 0,01 / 0,1: Gewichte je Indikator und Gütemaße auf den Testdaten
 * (Grundlage der Entscheidung für L2 = 0,1, Konzept 5.2, und der Diskussion zu H2).
 * <p>
 * Umsetzung TA-11 (Evaluationsmodus, Ausgabe als CSV nach {@code ./eval}). Alle Läufe verwenden dieselben Daten,
 * dieselbe Aufteilung und dieselben übrigen Einstellungen; nur die L2-Stärke ändert sich.
 */
public final class RegularizationComparison {

    public static final String FILE_NAME = "l2_comparison.csv";

    public static final double[] L2_STRENGTHS = {0.0, 0.01, 0.1};

    private RegularizationComparison() {
    }

    /** Trainiert je L2-Stärke ein Modell auf dem historischen Datensatz und schreibt die Vergleichstabelle. */
    public static Path write(Path historicalDirectory, ModelSettings base, Path outputDirectory) {
        CsvDatasetReader.Dataset dataset = CsvDatasetReader.readDirectory(historicalDirectory, Instant.EPOCH);
        Map<String, List<IndicatorSet>> indicators = IndicatorCalculator.calculateDataset(dataset.projects(),
                dataset.snapshots(), dataset.capacities());
        Map<String, GroundTruth> groundTruth = GroundTruth.read(historicalDirectory);

        List<String> header = new ArrayList<>(List.of("l2Strength", "intercept"));
        for (IndicatorCode code : IndicatorCode.values()) {
            header.add("w_" + code.name());
        }
        header.addAll(List.of("auc", "recallAt40", "precisionAt40", "recallAt70", "precisionAt70", "negativeWeights"));

        Path file = outputDirectory.resolve(FILE_NAME);
        try {
            Files.createDirectories(outputDirectory);
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
                 CSVPrinter printer = new CSVPrinter(writer,
                         CSVFormat.DEFAULT.builder().setDelimiter(';').setRecordSeparator("\n").get())) {
                printer.printRecord(header);
                for (double l2 : L2_STRENGTHS) {
                    ModelSettings settings = new ModelSettings(base.seed(), base.learningRate(), base.iterations(), l2,
                            base.horizonWeeks(), base.testShare());
                    ModelVersion model = ModelTrainer.train(indicators, groundTruth, settings, Instant.EPOCH,
                            historicalDirectory.toString()).model();
                    printer.printRecord(row(l2, model));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Schreiben von " + file + " fehlgeschlagen", e);
        }
        return file;
    }

    private static List<String> row(double l2, ModelVersion model) {
        List<String> row = new ArrayList<>(List.of(number(l2), number(model.getIntercept())));
        for (IndicatorCode code : IndicatorCode.values()) {
            row.add(number(model.parameter(code).getWeight()));
        }
        row.addAll(List.of(number(model.getAuc()), number(model.getRecallAt40()), number(model.getPrecisionAt40()),
                number(model.getRecallAt70()), number(model.getPrecisionAt70()),
                String.join(",", ModelTrainer.negativeWeights(model).stream().map(Enum::name).toList())));
        return row;
    }

    /** Dezimalpunkt, 6 Nachkommastellen (für Tabellenkalkulation und Auswertung). */
    private static String number(double value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }
}
