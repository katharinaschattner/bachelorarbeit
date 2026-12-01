package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.ReferenceLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;

/**
 * Eine Zeile der Portfolio-Übersicht: Stand eines Projekts in der gewählten Woche.
 * <p>
 * Umsetzung FA-12 (Portfolio-Übersicht), FA-05 (Trend), FA-10 (Haupttreiber mit fachlicher Bezeichnung) und TA-03
 * (unsichere Bewertungen und Datenqualitätswarnungen mit Grund).
 *
 * @param mainDriver        größter risikoerhöhender Faktor (fachliche Bezeichnung) oder {@code null}
 * @param mainDriverPoints  dessen Risikopunkte oder {@code null}
 * @param openAlerts        offene Alerts bis einschließlich der gewählten Woche
 * @param projectWeek       Projektwoche in der gewählten Woche
 * @param plannedWeeks      geplante Laufzeit in Wochen
 * @param uncertaintyReason Grund der Unsicherheit (nicht bewertbare Indikatoren) oder {@code null}
 * @param dataQualityReason Grund der Datenqualitätswarnung (unbekannte Werte) oder {@code null}
 * @param reference         Ergebnis des Referenzverfahrens (nur für die Evaluation)
 */
public record ProjectRow(String projectId, String name, String client, WarningLevel level, double score,
                         boolean trend, String mainDriver, Double mainDriverPoints, int openAlerts, int projectWeek,
                         int plannedWeeks, boolean uncertain, String uncertaintyReason, boolean dataQualityWarning,
                         String dataQualityReason, ReferenceLevel reference) {
}
