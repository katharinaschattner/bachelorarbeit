package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.domain.Role;

import java.util.Map;

/**
 * Fehlerfreie simulierte Werte eines Projekts in einer Woche (vor dem Einbau von Datenfehlern).
 * <p>
 * Umsetzung TA-11. Die Werte sind bereits so gerundet, wie sie in die CSV-Datei geschrieben werden.
 *
 * @param week Woche im Datensatz (global, nicht Projektwoche)
 */
public record WeekValues(int week, double plannedProgress, double actualProgress, double actualCost,
                         int openDefects, int newDefects, int closedDefects, int changeRequests,
                         Map<Role, Double> roleDemand) {
}
