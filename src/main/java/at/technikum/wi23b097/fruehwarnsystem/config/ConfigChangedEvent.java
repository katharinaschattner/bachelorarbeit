package at.technikum.wi23b097.fruehwarnsystem.config;

import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;

/**
 * Ereignis nach dem Speichern einer neuen Konfigurationsversion in der Oberfläche; löst die Neubewertung aller
 * Projekte aus (Alerts nur für die aktuellste Woche).
 * <p>
 * Umsetzung FA-07 und FA-01.
 */
public record ConfigChangedEvent(ConfigVersion version) {
}
