package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;

import java.util.List;

/**
 * Fehlerfreier synthetischer Datensatz inklusive Grundwahrheit (vor dem Einbau von Datenfehlern).
 * <p>
 * Umsetzung TA-11.
 *
 * @param name         {@code historical} oder {@code portfolio}
 * @param projects     Projekte mit Verlauf und Grundwahrheit
 * @param capacities   verfügbare Stunden je Rolle und Woche im exportierten Zeitraum
 * @param lastWeek     letzte exportierte Woche
 */
public record GeneratedDataset(String name, List<GeneratedProject> projects, List<CapacityValue> capacities,
                               int lastWeek) {

    /** Verfügbare Stunden einer Rolle in einer Woche. */
    public record CapacityValue(Role role, int week, double availableHours) {
    }

    /**
     * Projekt mit simuliertem Verlauf und Grundwahrheit (Konzept Abschnitt 7).
     *
     * @param project        Stammdaten
     * @param scenario       Szenario
     * @param triggerWeek    t₀ des auslösenden Ereignisses (bei Engpass: erste betroffene Woche), sonst {@code null}
     * @param criticalWeek   erste Woche im kritischen Zustand (Konzept 5.1), sonst {@code null}
     * @param bottleneckRole Rolle, durch deren Kapazitätseinbruch das Projekt betroffen ist, sonst {@code null}
     * @param bottleneckWeek erste vom Kapazitätseinbruch betroffene Woche, sonst {@code null}
     * @param weeks          vollständiger simulierter Verlauf (auch nach dem Beobachtungszeitraum)
     * @param manualRatings  Eintrag im Risikoregister je Woche (gleiche Reihenfolge wie {@code weeks});
     *                       {@code null} = nicht gepflegt
     */
    public record GeneratedProject(Project project, Scenario scenario, Integer triggerWeek, Integer criticalWeek,
                                   Role bottleneckRole, Integer bottleneckWeek, List<WeekValues> weeks,
                                   List<ManualRiskRating> manualRatings) {

        /** Problemfall für H3: Das Projekt erreicht den kritischen Zustand. */
        public boolean isProblemCase() {
            return criticalWeek != null;
        }

        /** „Betroffen, nicht kritisch“: Problemszenario oder Engpass, aber nie kritisch. */
        public boolean isAffectedNotCritical() {
            return criticalWeek == null && (scenario != Scenario.NORMAL || bottleneckWeek != null);
        }

        /** Verlauf bis einschließlich der angegebenen Woche. */
        public List<WeekValues> weeksUntil(int lastWeek) {
            return weeks.stream().filter(week -> week.week() <= lastWeek).toList();
        }
    }

    public long problemCaseCount() {
        return projects.stream().filter(GeneratedProject::isProblemCase).count();
    }

    public long affectedNotCriticalCount() {
        return projects.stream().filter(GeneratedProject::isAffectedNotCritical).count();
    }
}
