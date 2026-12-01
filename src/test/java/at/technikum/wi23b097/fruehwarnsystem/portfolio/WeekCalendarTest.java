package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Anzeige der Wochen als Kalenderwoche und Projektwoche. */
class WeekCalendarTest {

    // Start Montag 09.02.2026 in Datensatzwoche 6 → Woche 1 = Montag 05.01.2026; geplantes Ende Freitag nach 22 Wochen
    private final Project project = new Project("P001", "Test", "Kunde A", LocalDate.of(2026, 2, 9),
            LocalDate.of(2026, 7, 10), 100_000, null);

    @Test
    void derivesWeekOneAndIsoCalendarWeek() {
        WeekCalendar calendar = WeekCalendar.fromProject(project, 6);

        assertThat(calendar.weekOneMonday()).isEqualTo(LocalDate.of(2026, 1, 5));
        assertThat(calendar.label(1)).isEqualTo("KW 2/2026");
        assertThat(calendar.label(20)).isEqualTo("KW 21/2026");
    }

    @Test
    void projectWeekAndPlannedDuration() {
        assertThat(WeekCalendar.projectWeek(20, 6)).isEqualTo(15);
        assertThat(WeekCalendar.plannedWeeks(project)).isEqualTo(22);
    }
}
