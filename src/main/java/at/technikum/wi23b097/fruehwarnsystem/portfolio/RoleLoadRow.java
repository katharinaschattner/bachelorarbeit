package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorStatus;

import java.util.List;

/**
 * Auslastung einer gemeinsam genutzten Rolle in der gewählten Woche mit den Projekten, die sie benötigen.
 * <p>
 * Umsetzung FA-14 (teilw.): Engpässe gemeinsam genutzter Rollen anzeigen und betroffene Projekte markieren.
 *
 * @param load       Bedarf aller Projekte / Kapazität oder {@code null}, wenn unbekannt
 * @param overloaded {@code true}, wenn der Bedarf die Kapazität übersteigt (Auslastung &gt; 100 %)
 * @param projectIds Projekte mit Bedarf an der Rolle in dieser Woche (sortiert)
 * @param notes      Hinweise zu ersetzten oder unbekannten Werten (FA-21)
 */
public record RoleLoadRow(Role role, Double load, Double demand, Double capacity, boolean overloaded,
                          List<String> projectIds, IndicatorStatus status, List<String> notes) {
}
