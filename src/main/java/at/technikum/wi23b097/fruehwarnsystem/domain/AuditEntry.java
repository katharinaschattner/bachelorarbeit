package at.technikum.wi23b097.fruehwarnsystem.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.time.Instant;

/**
 * Eintrag im Audit-Log.
 * <p>
 * Umsetzung TA-06 (teilw.): Bewertungen, Alerts, Konfiguration, Modelltraining, Importe und
 * Nutzeraktionen werden protokolliert. Einträge werden nie geändert oder gelöscht, auch nicht beim Neuimport.
 */
@Entity
public class AuditEntry {

    /** Art des Ereignisses. */
    public enum Category {
        IMPORT("Datenimport"), MODEL("Modell"), CONFIG("Konfiguration"), ASSESSMENT("Bewertung"),
        ALERT("Alert erzeugt"), USER_ACTION("Nutzeraktion");

        private final String label;

        Category(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Instant timestamp;

    @Enumerated(EnumType.STRING)
    private Category category;

    /** Betroffenes Objekt, z. B. „Alert #12“ oder „Modellversion 3“; {@code null}, wenn nicht zutreffend. */
    private String objectRef;

    /** Betroffenes Projekt oder {@code null}. */
    private String projectId;

    /** Rolle bei Nutzeraktionen (TA-10: keine Person), sonst {@code null}. */
    @Enumerated(EnumType.STRING)
    private ActorRole actorRole;

    @Column(length = 2000)
    private String message;

    protected AuditEntry() {
    }

    public AuditEntry(Instant timestamp, Category category, String objectRef, String projectId, ActorRole actorRole,
                      String message) {
        this.timestamp = timestamp;
        this.category = category;
        this.objectRef = objectRef;
        this.projectId = projectId;
        this.actorRole = actorRole;
        this.message = message;
    }

    public Long getId() {
        return id;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public Category getCategory() {
        return category;
    }

    public String getObjectRef() {
        return objectRef;
    }

    public String getProjectId() {
        return projectId;
    }

    public ActorRole getActorRole() {
        return actorRole;
    }

    public String getMessage() {
        return message;
    }
}
