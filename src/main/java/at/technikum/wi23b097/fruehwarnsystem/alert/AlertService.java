package at.technikum.wi23b097.fruehwarnsystem.alert;

import at.technikum.wi23b097.fruehwarnsystem.audit.AuditService;
import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertEvent;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertEventRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshotRepository;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.WeekCalendar;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Bearbeitung von Alerts: bestätigen, verwerfen, wieder öffnen und kommentieren.
 * <p>
 * Umsetzung FA-16 und TA-06 (teilw.), TA-10:
 * <ul>
 *     <li>Bestätigen und Verwerfen sind nur bei offenen Alerts möglich; Verwerfen erfordert eine Begründung mit
 *     mindestens {@value #MIN_REASON_LENGTH} Zeichen.</li>
 *     <li>Bestätigte oder verworfene Alerts können wieder geöffnet werden, ebenfalls mit Begründung.</li>
 *     <li>Kommentare sind in jedem Status möglich, beliebig viele.</li>
 *     <li>Statt eines Namens wird nur eine Rolle gespeichert (keine personenbezogenen Daten).</li>
 *     <li>Jede Aktion erzeugt genau einen Eintrag im Verlauf des Alerts und genau einen Audit-Eintrag.</li>
 *     <li>Das System löst <b>keine Maßnahmen</b> aus; es hält nur die Entscheidung fest (Human in the Loop).</li>
 * </ul>
 */
@Service
public class AlertService {

    public static final int MIN_REASON_LENGTH = 10;

    private final AlertRepository alertRepository;
    private final AlertEventRepository eventRepository;
    private final ProjectRepository projectRepository;
    private final WeeklySnapshotRepository snapshotRepository;
    private final AuditService auditService;
    private final Clock clock;

    public AlertService(AlertRepository alertRepository, AlertEventRepository eventRepository,
                        ProjectRepository projectRepository, WeeklySnapshotRepository snapshotRepository,
                        AuditService auditService, Clock clock) {
        this.alertRepository = alertRepository;
        this.eventRepository = eventRepository;
        this.projectRepository = projectRepository;
        this.snapshotRepository = snapshotRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    /** Bestätigt einen offenen Alert; ein Kommentar ist optional. */
    @Transactional
    public Alert confirm(Long alertId, ActorRole role, String comment) {
        Alert alert = load(alertId);
        requireRole(role);
        requireStatus(alert, Alert.Status.OPEN, "Nur offene Alerts können bestätigt werden.");
        String text = blankToNull(comment);
        alert.decide(Alert.Status.CONFIRMED, text, role, clock.instant());
        record(alert, AlertEvent.Type.CONFIRMED, role, text);
        return alert;
    }

    /** Verwirft einen offenen Alert; Begründung Pflicht. */
    @Transactional
    public Alert dismiss(Long alertId, ActorRole role, String reason) {
        Alert alert = load(alertId);
        requireRole(role);
        requireStatus(alert, Alert.Status.OPEN, "Nur offene Alerts können verworfen werden.");
        String text = requireReason(reason, "Verwerfen");
        alert.decide(Alert.Status.DISMISSED, text, role, clock.instant());
        record(alert, AlertEvent.Type.DISMISSED, role, text);
        return alert;
    }

    /** Öffnet einen bestätigten oder verworfenen Alert wieder; Begründung Pflicht. */
    @Transactional
    public Alert reopen(Long alertId, ActorRole role, String reason) {
        Alert alert = load(alertId);
        requireRole(role);
        if (alert.getStatus() == Alert.Status.OPEN) {
            throw new AlertActionException("Der Alert ist bereits offen.");
        }
        String text = requireReason(reason, "Wieder öffnen");
        alert.decide(Alert.Status.OPEN, text, role, clock.instant());
        record(alert, AlertEvent.Type.REOPENED, role, text);
        return alert;
    }

    /** Ergänzt einen Kommentar; der Status bleibt unverändert. */
    @Transactional
    public Alert comment(Long alertId, ActorRole role, String text) {
        Alert alert = load(alertId);
        requireRole(role);
        String comment = blankToNull(text);
        if (comment == null) {
            throw new AlertActionException("Bitte einen Kommentar eingeben.");
        }
        record(alert, AlertEvent.Type.COMMENTED, role, comment);
        return alert;
    }

    /** Alerts zum Filter, neueste zuerst (Woche absteigend, bei gleicher Woche Rot vor Gelb). */
    @Transactional(readOnly = true)
    public List<AlertRow> list(AlertFilter filter) {
        List<Project> projects = projectRepository.findAll();
        WeekCalendar calendar = WeekCalendar.fromData(projects, snapshotRepository.findAll());
        Map<String, String> names = projects.stream().collect(Collectors.toMap(Project::getId, Project::getName));
        Map<Long, List<AlertEvent>> events = eventRepository.findAll().stream()
                .sorted(Comparator.comparing(AlertEvent::getId))
                .collect(Collectors.groupingBy(AlertEvent::getAlertId));
        return alertRepository.findAll().stream()
                .filter(filter::matches)
                .sorted(Comparator.comparingInt(Alert::getWeek).reversed()
                        .thenComparing(Comparator.comparing(Alert::getLevel).reversed())
                        .thenComparing(Comparator.comparing(Alert::getId).reversed()))
                .map(alert -> row(alert, names, calendar, events.getOrDefault(alert.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public long countOpen() {
        return alertRepository.findAll().stream().filter(alert -> alert.getStatus() == Alert.Status.OPEN).count();
    }

    /** Projekte mit Alerts (für den Projektfilter), nach ID sortiert. */
    @Transactional(readOnly = true)
    public Map<String, String> projectsWithAlerts() {
        Map<String, String> names = projectRepository.findAll().stream()
                .collect(Collectors.toMap(Project::getId, Project::getName));
        return alertRepository.findAll().stream().map(Alert::getProjectId).distinct().sorted()
                .collect(Collectors.toMap(Function.identity(), id -> names.getOrDefault(id, id),
                        (a, b) -> a, LinkedHashMap::new));
    }

    private AlertRow row(Alert alert, Map<String, String> names, WeekCalendar calendar, List<AlertEvent> events) {
        return new AlertRow(alert.getId(), alert.getProjectId(), names.getOrDefault(alert.getProjectId(),
                alert.getProjectId()), alert.getWeek(), calendar.label(alert.getWeek()), alert.getLevel(),
                alert.getPreviousLevel(), alert.getScore(), alert.isUncertain(), alert.getStatus(),
                alert.getDecisionReason(), alert.getDecidedByRole(), alert.getDecidedAt(), alert.getOrigin(), events);
    }

    private void record(Alert alert, AlertEvent.Type type, ActorRole role, String text) {
        Instant now = clock.instant();
        alertRepository.save(alert);
        eventRepository.save(new AlertEvent(alert.getId(), now, type, role, text));
        String objectRef = String.format("Alert #%d (%s, Woche %d, %s)", alert.getId(), alert.getProjectId(),
                alert.getWeek(), alert.getLevel().getLabel());
        String message = "Alert " + type.getLabel() + (text == null ? "" : " – " + text);
        auditService.log(AuditEntry.Category.USER_ACTION, objectRef, alert.getProjectId(), role, message);
    }

    private Alert load(Long alertId) {
        return alertRepository.findById(alertId)
                .orElseThrow(() -> new AlertActionException("Alert #" + alertId + " gibt es nicht."));
    }

    private static void requireRole(ActorRole role) {
        if (role == null) {
            throw new AlertActionException("Bitte eine Rolle wählen.");
        }
    }

    private static void requireStatus(Alert alert, Alert.Status expected, String message) {
        if (alert.getStatus() != expected) {
            throw new AlertActionException(message);
        }
    }

    private static String requireReason(String reason, String action) {
        String text = blankToNull(reason);
        if (text == null || text.length() < MIN_REASON_LENGTH) {
            throw new AlertActionException(action + " erfordert eine Begründung mit mindestens "
                    + MIN_REASON_LENGTH + " Zeichen.");
        }
        return text;
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
