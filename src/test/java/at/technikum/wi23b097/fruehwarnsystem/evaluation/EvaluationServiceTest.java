package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.config.ConfigSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvRow;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvTableReader;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Kurzlauf der Evaluation mit einem Seed und kleinen Stichproben (TA-11). */
class EvaluationServiceTest {

    @Test
    void writesAllTablesWithMetadataAndSummary(@TempDir Path directory) throws IOException {
        EvaluationSettings settings = new EvaluationSettings(true, directory, 1, 42, 5, 3, 20, 3, 0.02, 5, 0.05, 2, 5);
        Clock clock = Clock.fixed(Instant.parse("2026-10-26T10:00:00Z"), ZoneOffset.UTC);

        List<Path> files = new EvaluationService(settings, ModelSettings.defaults(), ConfigSettings.defaults(), clock)
                .run();

        assertThat(files).extracting(file -> file.getFileName().toString()).contains("h1_wiederholbarkeit.csv",
                "h1_robustheit.csv", "h2_erklaerung.csv", "h2_l2.csv", "h3_erkennung.csv", "h3_szenarien.csv",
                "h4_schwellen.csv", "h4_faktoren.csv", "ta08_laufzeit.csv", "zusammenfassung.csv",
                "zusammenfassung.md");
        String repeatability = Files.readString(directory.resolve("h1_wiederholbarkeit.csv"));
        assertThat(repeatability).contains("# Datum: 2026-10-26T10:00Z", "# Seeds: 42 bis 42", "# Git-Commit:");
        // FA-06: wiederholte Bewertung derselben Beobachtung liefert exakt denselben Score
        assertThat(rows(directory.resolve("h1_wiederholbarkeit.csv"), "max_abweichung_score").getFirst()
                .get("max_abweichung_score")).isEqualTo("0.000000");
        assertThat(rows(directory.resolve("h3_erkennung.csv"), "erkennungsrate_ab_trigger"))
                .hasSize(Detection.Method.values().length);
        assertThat(rows(directory.resolve("h4_schwellen.csv"), "rot_schwelle")).hasSize(9);
        assertThat(rows(directory.resolve("h4_faktoren.csv"), "indikator")).hasSize(8 * 3);
        assertThat(Files.readString(directory.resolve("zusammenfassung.md")))
                .contains("## " + EvaluationService.H3, "## H3 nach Szenario", "System (Rot)", "Risikoregister (hoch)",
                        "Erkennungsrate ab Problembeginn");
    }

    private static List<CsvRow> rows(Path file, String column) throws IOException {
        String withoutComments = Files.readAllLines(file).stream().filter(line -> !line.startsWith("#"))
                .collect(Collectors.joining("\n"));
        try (Reader reader = new StringReader(withoutComments)) {
            return CsvTableReader.read(reader, file.getFileName().toString(), List.of(column));
        }
    }
}
