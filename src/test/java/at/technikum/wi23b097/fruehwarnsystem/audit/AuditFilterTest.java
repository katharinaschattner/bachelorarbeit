package at.technikum.wi23b097.fruehwarnsystem.audit;

import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Filter der Audit-Log-Ansicht nach Art und Projekt (TA-06). */
class AuditFilterTest {

    private final AuditEntry action = new AuditEntry(Instant.EPOCH, AuditEntry.Category.USER_ACTION, "Alert #1",
            "P1", ActorRole.PMO, "Alert bestätigt");
    private final AuditEntry model = new AuditEntry(Instant.EPOCH, AuditEntry.Category.MODEL, "Modellversion 1",
            null, null, "trainiert");

    @Test
    void filtersByCategoryAndProject() {
        assertThat(AuditFilter.none().matches(action)).isTrue();
        assertThat(AuditFilter.none().matches(model)).isTrue();
        assertThat(new AuditFilter(AuditEntry.Category.USER_ACTION, null).matches(model)).isFalse();
        assertThat(new AuditFilter(null, "P1").matches(action)).isTrue();
        assertThat(new AuditFilter(null, "P1").matches(model)).isFalse();
        assertThat(new AuditFilter(AuditEntry.Category.USER_ACTION, "P2").matches(action)).isFalse();
    }
}
