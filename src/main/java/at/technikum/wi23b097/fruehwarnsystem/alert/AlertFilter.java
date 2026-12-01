package at.technikum.wi23b097.fruehwarnsystem.alert;

import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;

import java.util.Set;

/**
 * Filter der Alert-Ansicht.
 * <p>
 * Umsetzung FA-16: filterbar nach Status, Stufe, Projekt und Woche; Standard sind die offenen Alerts.
 *
 * @param statuses  angezeigte Status; leer = alle
 * @param levels    angezeigte Stufen; leer = alle
 * @param projectId Projekt oder {@code null} = alle
 * @param week      Datensatzwoche oder {@code null} = alle
 */
public record AlertFilter(Set<Alert.Status> statuses, Set<WarningLevel> levels, String projectId, Integer week) {

    /** Standard: nur offene Alerts. */
    public static AlertFilter openOnly() {
        return new AlertFilter(Set.of(Alert.Status.OPEN), Set.of(), null, null);
    }

    public boolean matches(Alert alert) {
        return (statuses.isEmpty() || statuses.contains(alert.getStatus()))
                && (levels.isEmpty() || levels.contains(alert.getLevel()))
                && (projectId == null || projectId.equals(alert.getProjectId()))
                && (week == null || week == alert.getWeek());
    }
}
