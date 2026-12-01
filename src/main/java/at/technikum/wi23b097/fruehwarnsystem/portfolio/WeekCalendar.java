package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/**
 * Übersetzt die fortlaufenden Wochen eines Datensatzes in Kalenderwochen und Projektwochen für die Oberfläche.
 * <p>
 * Umsetzung FA-12/FA-13 (verständliche Anzeige) und FA-21 (Datenstand): Woche 1 eines Datensatzes ist die Woche,
 * in der ein Projekt mit seiner ersten Datenwoche beginnt; daraus folgt der Montag von Woche 1. Angezeigt werden
 * „KW 21/2026“ (ISO-Kalenderwoche) und „Projektwoche 12 von 30“.
 *
 * @param weekOneMonday Montag der Datensatzwoche 1
 */
public record WeekCalendar(LocalDate weekOneMonday) {

    /** Leitet den Kalender aus Projektstart und erster Datenwoche eines Projekts ab. */
    public static WeekCalendar fromProject(Project project, int firstWeek) {
        LocalDate monday = project.getStartDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return new WeekCalendar(monday.minusWeeks(firstWeek - 1L));
    }

    /**
     * Kalender des gespeicherten Datenstands: abgeleitet vom Projekt mit der kleinsten ID, das Wochenstände hat
     * (alle Projekte eines Datensatzes teilen dieselbe Wochenzählung). Ohne Daten wird ersatzweise der 05.01.2026
     * als Woche 1 verwendet.
     */
    public static WeekCalendar fromData(Collection<Project> projects, Collection<WeeklySnapshot> snapshots) {
        Map<String, Integer> firstWeeks = new HashMap<>();
        snapshots.forEach(snapshot -> firstWeeks.merge(snapshot.getProjectId(), snapshot.getWeek(), Math::min));
        return projects.stream().filter(project -> firstWeeks.containsKey(project.getId()))
                .min(Comparator.comparing(Project::getId))
                .map(project -> fromProject(project, firstWeeks.get(project.getId())))
                .orElse(new WeekCalendar(LocalDate.of(2026, 1, 5)));
    }

    /** Montag einer Datensatzwoche. */
    public LocalDate mondayOf(int week) {
        return weekOneMonday.plusWeeks(week - 1L);
    }

    /** Beschriftung als ISO-Kalenderwoche, z. B. „KW 21/2026“. */
    public String label(int week) {
        LocalDate monday = mondayOf(week);
        return String.format("KW %d/%d", monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
                monday.get(IsoFields.WEEK_BASED_YEAR));
    }

    /** Projektwoche (1, 2, …) einer Datensatzwoche. */
    public static int projectWeek(int week, int firstWeek) {
        return week - firstWeek + 1;
    }

    /** Geplante Laufzeit in Wochen (vom Projektstart bis einschließlich der Woche des geplanten Endes). */
    public static int plannedWeeks(Project project) {
        long days = ChronoUnit.DAYS.between(project.getStartDate(), project.getPlannedEndDate()) + 1;
        return (int) Math.ceil(days / 7.0);
    }
}
