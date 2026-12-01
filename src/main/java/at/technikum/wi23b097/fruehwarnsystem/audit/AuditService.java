package at.technikum.wi23b097.fruehwarnsystem.audit;

import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntryRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/**
 * Schreibt und liest das Audit-Log.
 * <p>
 * Umsetzung TA-06 (teilw.): Einträge werden nur angelegt, nie geändert oder gelöscht. Gelesen wird über
 * {@link #list(AuditFilter)}, das neueste zuerst.
 */
@Service
public class AuditService {

    private final AuditEntryRepository repository;
    private final Clock clock;

    public AuditService(AuditEntryRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Systemereignis ohne Projekt- und Rollenbezug. */
    @Transactional
    public AuditEntry log(AuditEntry.Category category, String objectRef, String message) {
        return log(category, objectRef, null, null, message);
    }

    @Transactional
    public AuditEntry log(AuditEntry.Category category, String objectRef, String projectId, ActorRole role,
                          String message) {
        return repository.save(new AuditEntry(clock.instant(), category, objectRef, projectId, role, message));
    }

    /** Einträge, die zum Filter passen, neueste zuerst. */
    @Transactional(readOnly = true)
    public List<AuditEntry> list(AuditFilter filter) {
        return repository.findAll(Sort.by(Sort.Direction.DESC, "id")).stream().filter(filter::matches).toList();
    }
}
