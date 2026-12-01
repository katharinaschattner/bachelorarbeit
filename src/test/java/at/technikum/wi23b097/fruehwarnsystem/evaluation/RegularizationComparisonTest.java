package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.data.CsvRow;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvTableReader;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratorSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Vergleichstabelle der L2-Stärken als CSV (TA-11, Grundlage Konzept 5.2). */
class RegularizationComparisonTest {

    @Test
    void writesOneRowPerL2StrengthAndFlagsNegativeWeights(@TempDir Path directory) throws IOException {
        new SyntheticDataService(GeneratorSettings.defaults()).generate(directory);

        Path file = RegularizationComparison.write(directory.resolve("historical"), ModelSettings.defaults(),
                directory.resolve("eval"));

        List<CsvRow> rows;
        try (Reader reader = Files.newBufferedReader(file)) {
            rows = CsvTableReader.read(reader, RegularizationComparison.FILE_NAME,
                    List.of("l2Strength", "w_SPI", "auc", "recallAt70", "precisionAt70", "negativeWeights"));
        }
        assertThat(rows).extracting(row -> row.get("l2Strength")).containsExactly("0.000000", "0.010000", "0.100000");
        assertThat(rows.get(0).get("negativeWeights")).contains("SPI");
        assertThat(rows.get(2).get("negativeWeights")).isNull();
        assertThat(Double.parseDouble(rows.get(2).get("w_SPI"))).isPositive();
    }
}
