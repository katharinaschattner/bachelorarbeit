package at.technikum.wi23b097.fruehwarnsystem.alert;

import at.technikum.wi23b097.fruehwarnsystem.audit.AuditFilter;
import at.technikum.wi23b097.fruehwarnsystem.audit.AuditService;
import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertEvent;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertEventRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntryRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.ui.AlertsView;
import at.technikum.wi23b097.fruehwarnsystem.ui.AuditLogView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Bearbeitung von Alerts (FA-16): Regeln, Verlauf, genau ein Audit-Eintrag je Aktion (TA-06), Rolle statt Name
 * (TA-10).
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:alertservicetest")
class AlertServiceTest {

    @Autowired
    private AlertService service;
    @Autowired
    private AuditService auditService;
    @Autowired
    private AlertRepository alertRepository;
    @Autowired
    private AlertEventRepository eventRepository;
    @Autowired
    private AuditEntryRepository auditRepository;
    @Autowired
    private ProjectRepository projectRepository;

    private Alert yellow;
    private Alert red;

    @BeforeEach
    void seed() {
        eventRepository.deleteAll();
        alertRepository.deleteAll();
        auditRepository.deleteAll();
        projectRepository.deleteAll();
        projectRepository.save(new Project("P1", "Kundenportal P1", "Kunde A", LocalDate.of(2026, 1, 5),
                LocalDate.of(2026, 6, 26), 100_000, null));
        yellow = alertRepository.save(new Alert("P1", 3, WarningLevel.YELLOW, WarningLevel.GREEN, 45, false, 1L, 1L,
                Instant.EPOCH));
        red = alertRepository.save(new Alert("P1", 5, WarningLevel.RED, WarningLevel.YELLOW, 80, true, 1L, 1L,
                Instant.EPOCH));
    }

    private long userActions() {
        return auditService.list(new AuditFilter(AuditEntry.Category.USER_ACTION, null)).size();
    }

    @Test
    void dismissWithoutSufficientReasonIsRejectedAndChangesNothing() {
        assertThatThrownBy(() -> service.dismiss(red.getId(), ActorRole.PMO, null))
                .isInstanceOf(AlertActionException.class).hasMessageContaining("mindestens 10 Zeichen");
        assertThatThrownBy(() -> service.dismiss(red.getId(), ActorRole.PMO, "  zu kurz "))
                .isInstanceOf(AlertActionException.class);

        assertThat(alertRepository.findById(red.getId()).orElseThrow().getStatus()).isEqualTo(Alert.Status.OPEN);
        assertThat(eventRepository.count()).isZero();
        assertThat(userActions()).isZero();
    }

    @Test
    void everyActionCreatesExactlyOneEventAndOneAuditEntry() {
        service.confirm(red.getId(), ActorRole.PMO, null);
        assertThat(userActions()).isEqualTo(1);
        service.comment(red.getId(), ActorRole.PROJECT_LEAD, "Erster Kommentar");
        service.comment(red.getId(), ActorRole.DIVISION_LEAD, "Zweiter Kommentar");
        assertThat(userActions()).isEqualTo(3);
        service.dismiss(yellow.getId(), ActorRole.DIVISION_LEAD, "Nur kurzfristige Schwankung");
        assertThat(userActions()).isEqualTo(4);

        Alert confirmed = alertRepository.findById(red.getId()).orElseThrow();
        assertThat(confirmed.getStatus()).isEqualTo(Alert.Status.CONFIRMED);
        assertThat(confirmed.getDecidedByRole()).isEqualTo(ActorRole.PMO);
        assertThat(eventRepository.findByAlertIdOrderById(red.getId())).extracting(AlertEvent::getType)
                .containsExactly(AlertEvent.Type.CONFIRMED, AlertEvent.Type.COMMENTED, AlertEvent.Type.COMMENTED);
        AuditEntry last = auditService.list(AuditFilter.none()).getFirst();
        assertThat(last.getActorRole()).isEqualTo(ActorRole.DIVISION_LEAD);
        assertThat(last.getProjectId()).isEqualTo("P1");
        assertThat(last.getObjectRef()).contains("Alert #" + yellow.getId());
        assertThat(last.getMessage()).contains("verworfen").contains("Nur kurzfristige Schwankung");
    }

    @Test
    void closedAlertCanBeReopenedWithReasonOnly() {
        service.dismiss(red.getId(), ActorRole.PMO, "Bekannter Sondereffekt");

        assertThatThrownBy(() -> service.reopen(red.getId(), ActorRole.PMO, "kurz"))
                .isInstanceOf(AlertActionException.class);
        assertThatThrownBy(() -> service.confirm(red.getId(), ActorRole.PMO, null))
                .isInstanceOf(AlertActionException.class).hasMessageContaining("Nur offene");
        service.reopen(red.getId(), ActorRole.PROJECT_LEAD, "Lage hat sich doch verschärft");

        Alert reopened = alertRepository.findById(red.getId()).orElseThrow();
        assertThat(reopened.getStatus()).isEqualTo(Alert.Status.OPEN);
        assertThat(reopened.getDecisionReason()).isEqualTo("Lage hat sich doch verschärft");
        assertThatThrownBy(() -> service.reopen(red.getId(), ActorRole.PMO, "Bereits offen, trotzdem"))
                .isInstanceOf(AlertActionException.class).hasMessageContaining("bereits offen");
    }

    @Test
    void roleIsRequiredAndCommentMustNotBeEmpty() {
        assertThatThrownBy(() -> service.confirm(red.getId(), null, null))
                .isInstanceOf(AlertActionException.class).hasMessageContaining("Rolle");
        assertThatThrownBy(() -> service.comment(red.getId(), ActorRole.PMO, "   "))
                .isInstanceOf(AlertActionException.class);
        assertThat(userActions()).isZero();
    }

    @Test
    void listShowsOpenAlertsNewestFirstWithLabels() {
        service.confirm(yellow.getId(), ActorRole.PMO, "erledigt");

        List<AlertRow> open = service.list(AlertFilter.openOnly());
        List<AlertRow> all = service.list(new AlertFilter(Set.of(), Set.of(), null, null));

        assertThat(open).extracting(AlertRow::alertId).containsExactly(red.getId());
        assertThat(all).extracting(AlertRow::week).containsExactly(5, 3);
        assertThat(all.getFirst().projectName()).isEqualTo("Kundenportal P1");
        assertThat(all.getFirst().weekLabel()).startsWith("KW ");
        assertThat(all.get(1).events()).hasSize(1);
        assertThat(service.countOpen()).isEqualTo(1);
    }

    @Test
    void viewsCanBeBuilt() {
        assertThatCode(() -> new AlertsView(service)).doesNotThrowAnyException();
        assertThatCode(() -> new AuditLogView(auditService, projectRepository)).doesNotThrowAnyException();
    }
}
