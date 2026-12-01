package at.technikum.wi23b097.fruehwarnsystem.data;

/**
 * Meldung der Importprüfung zu einer Zeile oder Datei.
 * <p>
 * Umsetzung TA-03: Probleme werden sichtbar gemacht statt stillschweigend übergangen.
 *
 * @param severity Schwere (Fehler = Zeile verworfen, Warnung = Zeile übernommen)
 * @param file     Dateiname
 * @param line     Zeilennummer in der Datei (Kopfzeile = 1), 0 wenn nicht zeilenbezogen
 * @param message  Beschreibung auf Deutsch
 */
public record ImportIssue(Severity severity, String file, int line, String message) {

    public enum Severity {
        ERROR, WARNING
    }

    @Override
    public String toString() {
        String location = line > 0 ? file + ", Zeile " + line : file;
        return (severity == Severity.ERROR ? "Fehler" : "Warnung") + " (" + location + "): " + message;
    }
}
