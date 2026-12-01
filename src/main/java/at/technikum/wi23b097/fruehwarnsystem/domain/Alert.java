package at.technikum.wi23b097.fruehwarnsystem.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * Alert bei Wechsel eines Projekts in eine höhere Warnstufe (Konzept Abschnitt 6).
 * <p>
 * Umsetzung FA-04 und FA-16 (Status für bestätigen / verwerfen mit Begründung / wieder öffnen; das System löst
 * keine Maßnahmen aus). Ein Alert ist eindeutig über (projectId, Woche, Stufe). Alerts und Entscheidungen bleiben bei einem
 * Neuimport erhalten; eine erneute Bewertung legt keine Duplikate an.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"projectId", "week", "level"}))
public class Alert {

    /** Bearbeitungsstand (FA-16). */
    public enum Status {
        OPEN("offen"), CONFIRMED("bestätigt"), DISMISSED("verworfen");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    /** Anlass, zu dem der Alert entstanden ist. */
    public enum Origin {
        ASSESSMENT("Neubewertung nach Import"), CONFIG_CHANGE("durch Konfigurationsänderung");

        private final String label;

        Origin(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private Origin origin = Origin.ASSESSMENT;

    private String projectId;
    private int week;

    @Enumerated(EnumType.STRING)
    private WarningLevel level;

    /** Stufe der Vorwoche; {@code null} = erste Bewertung des Projekts („keine Bewertung“). */
    @Enumerated(EnumType.STRING)
    private WarningLevel previousLevel;

    private double score;
    private boolean uncertain;
    private Long modelVersionId;
    private Long configVersionId;
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    private Status status = Status.OPEN;

    @Column(length = 2000)
    private String decisionReason;

    private Instant decidedAt;

    /** Rolle, die den Status zuletzt geändert hat (TA-10: keine Person). */
    @Enumerated(EnumType.STRING)
    private ActorRole decidedByRole;

    protected Alert() {
    }

    public Alert(String projectId, int week, WarningLevel level, WarningLevel previousLevel, double score,
                 boolean uncertain, Long modelVersionId, Long configVersionId, Instant createdAt) {
        this(projectId, week, level, previousLevel, score, uncertain, modelVersionId, configVersionId, createdAt,
                Origin.ASSESSMENT);
    }

    public Alert(String projectId, int week, WarningLevel level, WarningLevel previousLevel, double score,
                 boolean uncertain, Long modelVersionId, Long configVersionId, Instant createdAt, Origin origin) {
        this.origin = origin;
        this.projectId = projectId;
        this.week = week;
        this.level = level;
        this.previousLevel = previousLevel;
        this.score = score;
        this.uncertain = uncertain;
        this.modelVersionId = modelVersionId;
        this.configVersionId = configVersionId;
        this.createdAt = createdAt;
    }

    /**
     * Hält eine Statusänderung fest (FA-16). Die fachlichen Regeln (zulässige Übergänge, Pflicht zur Begründung)
     * prüft {@code AlertService}; der vollständige Verlauf steht in {@link AlertEvent}.
     */
    public void decide(Status newStatus, String reason, ActorRole role, Instant at) {
        this.status = newStatus;
        this.decisionReason = reason;
        this.decidedByRole = role;
        this.decidedAt = at;
    }

    public Long getId() {
        return id;
    }

    /** Anlass der Entstehung; ältere Datensätze ohne Angabe gelten als Neubewertung. */
    public Origin getOrigin() {
        return origin == null ? Origin.ASSESSMENT : origin;
    }

    public String getProjectId() {
        return projectId;
    }

    public int getWeek() {
        return week;
    }

    public WarningLevel getLevel() {
        return level;
    }

    public WarningLevel getPreviousLevel() {
        return previousLevel;
    }

    public double getScore() {
        return score;
    }

    public boolean isUncertain() {
        return uncertain;
    }

    public Long getModelVersionId() {
        return modelVersionId;
    }

    public Long getConfigVersionId() {
        return configVersionId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Status getStatus() {
        return status;
    }

    public String getDecisionReason() {
        return decisionReason;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public ActorRole getDecidedByRole() {
        return decidedByRole;
    }
}
