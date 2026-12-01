package at.technikum.wi23b097.fruehwarnsystem.alert;

import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Filter der Alert-Ansicht (FA-16). */
class AlertFilterTest {

    private static Alert alert(String projectId, int week, WarningLevel level, Alert.Status status) {
        Alert alert = new Alert(projectId, week, level, null, 50, false, 1L, 1L, Instant.EPOCH);
        if (status != Alert.Status.OPEN) {
            alert.decide(status, "Begründung mit genug Zeichen", ActorRole.PMO, Instant.EPOCH);
        }
        return alert;
    }

    @Test
    void defaultShowsOnlyOpenAlerts() {
        AlertFilter filter = AlertFilter.openOnly();

        assertThat(filter.matches(alert("P1", 3, WarningLevel.RED, Alert.Status.OPEN))).isTrue();
        assertThat(filter.matches(alert("P1", 3, WarningLevel.RED, Alert.Status.CONFIRMED))).isFalse();
        assertThat(filter.matches(alert("P1", 3, WarningLevel.RED, Alert.Status.DISMISSED))).isFalse();
    }

    @Test
    void filtersByLevelProjectAndWeek() {
        AlertFilter filter = new AlertFilter(Set.of(), Set.of(WarningLevel.RED), "P1", 3);

        assertThat(filter.matches(alert("P1", 3, WarningLevel.RED, Alert.Status.CONFIRMED))).isTrue();
        assertThat(filter.matches(alert("P1", 3, WarningLevel.YELLOW, Alert.Status.OPEN))).isFalse();
        assertThat(filter.matches(alert("P2", 3, WarningLevel.RED, Alert.Status.OPEN))).isFalse();
        assertThat(filter.matches(alert("P1", 4, WarningLevel.RED, Alert.Status.OPEN))).isFalse();
    }
}
