package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Zugriff auf das Audit-Log (TA-06). */
public interface AuditEntryRepository extends JpaRepository<AuditEntry, Long> {

    List<AuditEntry> findByCategoryOrderById(AuditEntry.Category category);
}
