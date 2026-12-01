package at.technikum.wi23b097.fruehwarnsystem.data;

/**
 * Ereignis nach einem erfolgreichen Import; löst die automatische Neubewertung aus.
 * <p>
 * Umsetzung FA-01 (automatische Neubewertung nach jedem Datenimport).
 */
public record DataImportedEvent(ImportReport report) {
}
