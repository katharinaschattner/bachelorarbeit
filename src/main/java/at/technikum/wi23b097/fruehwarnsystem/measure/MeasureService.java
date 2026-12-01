package at.technikum.wi23b097.fruehwarnsystem.measure;

import at.technikum.wi23b097.fruehwarnsystem.alert.AlertService;
import at.technikum.wi23b097.fruehwarnsystem.audit.AuditService;
import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureDecision;
import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureDecisionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/**
 * Hält Entscheidungen über Maßnahmenvorschläge fest: übernehmen oder verwerfen.
 * <p>
 * Umsetzung FA-16, TA-06 (teilw.) und TA-10:
 * <ul>
 *     <li>Je (Projekt, Woche, Katalogcode) ist nur eine Entscheidung möglich.</li>
 *     <li>Verwerfen erfordert wie bei Alerts eine Begründung mit mindestens {@value AlertService#MIN_REASON_LENGTH}
 *     Zeichen; beim Übernehmen ist ein Kommentar optional.</li>
 *     <li>Statt eines Namens wird nur eine Rolle gespeichert.</li>
 *     <li>Jede Entscheidung erzeugt einen Audit-Eintrag (Kategorie „Nutzeraktion“).</li>
 *     <li>„Übernehmen“ hält nur die Entscheidung fest. Das System löst <b>keine Maßnahme</b> aus.</li>
 * </ul>
 */
@Service
public class MeasureService {

    private final MeasureDecisionRepository repository;
    private final MeasureCatalog catalog;
    private final AuditService auditService;
    private final Clock clock;

    public MeasureService(MeasureDecisionRepository repository, MeasureCatalog catalog, AuditService auditService,
                          Clock clock) {
        this.repository = repository;
        this.catalog = catalog;
        this.auditService = auditService;
        this.clock = clock;
    }

    /** Übernimmt einen Vorschlag; ein Kommentar ist optional. */
    @Transactional
    public MeasureDecision adopt(String projectId, int week, String measureCode, ActorRole role, String comment) {
        return decide(projectId, week, measureCode, MeasureDecision.Decision.ADOPTED, role, blankToNull(comment));
    }

    /** Verwirft einen Vorschlag; Begründung Pflicht. */
    @Transactional
    public MeasureDecision dismiss(String projectId, int week, String measureCode, ActorRole role, String reason) {
        String text = blankToNull(reason);
        if (text == null || text.length() < AlertService.MIN_REASON_LENGTH) {
            throw new MeasureDecisionException("Verwerfen erfordert eine Begründung mit mindestens "
                    + AlertService.MIN_REASON_LENGTH + " Zeichen.");
        }
        return decide(projectId, week, measureCode, MeasureDecision.Decision.DISMISSED, role, text);
    }

    /** Entscheidungen eines Projekts in einer Woche, in der Reihenfolge der Entscheidung. */
    @Transactional(readOnly = true)
    public List<MeasureDecision> decisions(String projectId, int week) {
        return repository.findByProjectIdAndWeekOrderById(projectId, week);
    }

    private MeasureDecision decide(String projectId, int week, String measureCode, MeasureDecision.Decision decision,
                                   ActorRole role, String text) {
        if (role == null) {
            throw new MeasureDecisionException("Bitte eine Rolle wählen.");
        }
        MeasureCatalogEntry entry = catalog.find(measureCode).orElseThrow(() ->
                new MeasureDecisionException("Die Maßnahme " + measureCode + " steht nicht im Katalog."));
        if (repository.existsByProjectIdAndWeekAndMeasureCode(projectId, week, measureCode)) {
            throw new MeasureDecisionException("Über die Maßnahme " + measureCode + " wurde für diese Woche bereits "
                    + "entschieden.");
        }
        MeasureDecision saved = repository.save(new MeasureDecision(projectId, week, measureCode, entry.indicator(),
                entry.strategy(), entry.text(), decision, text, role, clock.instant()));
        String message = String.format("Maßnahmenvorschlag %s (Woche %d, Treiber %s, Strategie %s): „%s“%s – das "
                        + "System hat keine Maßnahme ausgelöst", decision.getLabel(), week,
                entry.indicator().getRiskLabel(), entry.strategy().getLabel(), entry.text(),
                text == null ? "" : " – " + text);
        auditService.log(AuditEntry.Category.USER_ACTION, "Maßnahme " + measureCode, projectId, role, message);
        return saved;
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
