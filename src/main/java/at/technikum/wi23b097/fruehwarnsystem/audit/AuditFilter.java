package at.technikum.wi23b097.fruehwarnsystem.audit;

import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;

/**
 * Filter der Audit-Log-Ansicht.
 * <p>
 * Umsetzung TA-06 (teilw.): filterbar nach Art und Projekt.
 *
 * @param category  Art oder {@code null} = alle
 * @param projectId Projekt oder {@code null} = alle
 */
public record AuditFilter(AuditEntry.Category category, String projectId) {

    public static AuditFilter none() {
        return new AuditFilter(null, null);
    }

    public boolean matches(AuditEntry entry) {
        return (category == null || entry.getCategory() == category)
                && (projectId == null || projectId.equals(entry.getProjectId()));
    }
}
