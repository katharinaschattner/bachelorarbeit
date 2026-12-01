package at.technikum.wi23b097.fruehwarnsystem.data;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Liest eine CSV-Datei mit Kopfzeile in {@link CsvRow}s.
 * <p>
 * Umsetzung TA-01 (teilw.). Format: Trennzeichen Semikolon, Dezimalpunkt, Datumswerte ISO (JJJJ-MM-TT),
 * Kodierung UTF-8, erste Zeile enthält die Spaltennamen.
 */
public final class CsvTableReader {

    static final char DELIMITER = ';';

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setDelimiter(DELIMITER)
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(true)
            .setTrim(true)
            .get();

    private CsvTableReader() {
    }

    /**
     * Liest alle Zeilen und prüft, ob die erwarteten Spalten vorhanden sind.
     *
     * @throws CsvFormatException wenn die Datei nicht lesbar ist oder Spalten fehlen
     */
    public static List<CsvRow> read(Reader reader, String fileName, List<String> requiredColumns) {
        try (CSVParser parser = FORMAT.parse(reader)) {
            List<String> header = parser.getHeaderNames();
            List<String> missing = requiredColumns.stream().filter(column -> !header.contains(column)).toList();
            if (!missing.isEmpty()) {
                throw new CsvFormatException(fileName + ": fehlende Spalten " + missing);
            }
            List<CsvRow> rows = new ArrayList<>();
            for (CSVRecord record : parser) {
                int line = (int) record.getRecordNumber() + 1;
                rows.add(new CsvRow(line, record.toMap()));
            }
            return rows;
        } catch (IOException | IllegalArgumentException | IllegalStateException e) {
            throw new CsvFormatException(fileName + ": Datei konnte nicht gelesen werden (" + e.getMessage() + ")", e);
        }
    }
}
