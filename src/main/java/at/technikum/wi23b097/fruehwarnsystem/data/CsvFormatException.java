package at.technikum.wi23b097.fruehwarnsystem.data;

/**
 * Die CSV-Datei hat nicht das erwartete Format (z. B. fehlende Spalten); der Import wird abgebrochen.
 * <p>
 * Umsetzung TA-01 und TA-03.
 */
public class CsvFormatException extends RuntimeException {

    public CsvFormatException(String message) {
        super(message);
    }

    public CsvFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
