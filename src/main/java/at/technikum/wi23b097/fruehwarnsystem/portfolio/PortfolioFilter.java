package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Filter der Portfolio-Übersicht.
 * <p>
 * Umsetzung FA-12 (filterbar) und FA-14 (Filter auf die Projekte einer Rolle).
 *
 * @param levels         angezeigte Warnstufen; leer = alle
 * @param onlyOpenAlerts nur Projekte mit offenen Alerts
 * @param onlyTrend      nur Projekte mit Trend-Kennzeichen
 * @param searchText     Freitext (Projekt-ID, Projektname, Kunde); leer = keine Einschränkung
 * @param role           Rolle, auf deren Projekte gefiltert wird, oder {@code null}
 * @param roleProjectIds Projekte dieser Rolle in der gewählten Woche
 */
public record PortfolioFilter(Set<WarningLevel> levels, boolean onlyOpenAlerts, boolean onlyTrend, String searchText,
                              Role role, Set<String> roleProjectIds) {

    public static PortfolioFilter none() {
        return new PortfolioFilter(Set.of(), false, false, "", null, Set.of());
    }

    public boolean matches(ProjectRow row) {
        if (!levels.isEmpty() && !levels.contains(row.level())) {
            return false;
        }
        if (onlyOpenAlerts && row.openAlerts() == 0) {
            return false;
        }
        if (onlyTrend && !row.trend()) {
            return false;
        }
        if (role != null && !roleProjectIds.contains(row.projectId())) {
            return false;
        }
        String text = searchText == null ? "" : searchText.strip().toLowerCase(Locale.GERMAN);
        return text.isEmpty() || contains(row.projectId(), text) || contains(row.name(), text)
                || contains(row.client(), text);
    }

    public List<ProjectRow> apply(List<ProjectRow> rows) {
        return rows.stream().filter(this::matches).toList();
    }

    private static boolean contains(String value, String text) {
        return value != null && value.toLowerCase(Locale.GERMAN).contains(text);
    }
}
