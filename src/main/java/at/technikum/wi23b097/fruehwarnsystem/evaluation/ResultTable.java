package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Eine Ergebnistabelle der Evaluation, geschrieben als CSV (Trennzeichen {@code ;}, Dezimalpunkt).
 * <p>
 * Umsetzung TA-11: Jede Datei beginnt mit Metadatenzeilen ({@code # …}: Datum, Seeds, Einstellungen, Git-Commit),
 * damit jede Zahl ihrer Entstehung zugeordnet werden kann.
 */
public final class ResultTable {

    private final String fileName;
    private final List<String> header;
    private final List<List<String>> rows = new ArrayList<>();

    public ResultTable(String fileName, String... header) {
        this.fileName = fileName;
        this.header = List.of(header);
    }

    /** Fügt eine Zeile an; Zahlen werden mit 6 Nachkommastellen geschrieben, {@code NaN} als leere Zelle. */
    public ResultTable add(Object... values) {
        if (values.length != header.size()) {
            throw new IllegalArgumentException("Spaltenanzahl passt nicht zu " + fileName);
        }
        List<String> row = new ArrayList<>();
        for (Object value : values) {
            row.add(cell(value));
        }
        rows.add(row);
        return this;
    }

    public List<List<String>> rows() {
        return rows;
    }

    public Path write(Path directory, List<String> metadata) {
        Path file = directory.resolve(fileName);
        try {
            Files.createDirectories(directory);
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
                 CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setDelimiter(';')
                         .setRecordSeparator("\n").setCommentMarker('#').get())) {
                for (String line : metadata) {
                    printer.printComment(line);
                }
                printer.printRecord(header);
                for (List<String> row : rows) {
                    printer.printRecord(row);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Schreiben von " + file + " fehlgeschlagen", e);
        }
        return file;
    }

    static String cell(Object value) {
        if (value instanceof Double number) {
            return number.isNaN() ? "" : String.format(Locale.ROOT, "%.6f", number);
        }
        return String.valueOf(value);
    }
}
