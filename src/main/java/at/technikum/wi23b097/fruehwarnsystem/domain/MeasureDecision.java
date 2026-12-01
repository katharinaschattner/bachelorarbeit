package at.technikum.wi23b097.fruehwarnsystem.domain;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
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
 * Entscheidung über einen Maßnahmenvorschlag eines Projekts in einer Woche: übernommen oder verworfen.
 * <p>
 * Umsetzung FA-16 (Mensch entscheidet, das System löst keine Maßnahme aus), TA-06 (nachvollziehbar) und TA-10 (nur
 * die Rolle, keine Person). Je (Projekt, Woche, Katalogcode) gibt es höchstens eine Entscheidung. Indikator,
 * Strategie und Text werden zum Entscheidungszeitpunkt mitgespeichert, damit die Entscheidung auch nach einer
 * Änderung des Katalogs lesbar bleibt. Einträge werden nie geändert oder gelöscht, auch nicht beim Neuimport.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"projectId", "week", "measureCode"}))
public class MeasureDecision {

    /** Entscheidung über den Vorschlag. */
    public enum Decision {
        ADOPTED("übernommen"), DISMISSED("verworfen");

        private final String label;

        Decision(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String projectId;

    private int week;

    private String measureCode;

    @Enumerated(EnumType.STRING)
    private IndicatorCode indicator;

    @Enumerated(EnumType.STRING)
    private MeasureStrategy strategy;

    @Column(length = 500)
    private String measureText;

    @Enumerated(EnumType.STRING)
    private Decision decision;

    /** Begründung (Pflicht beim Verwerfen) bzw. optionaler Kommentar beim Übernehmen. */
    @Column(length = 2000)
    private String reason;

    @Enumerated(EnumType.STRING)
    private ActorRole role;

    private Instant decidedAt;

    protected MeasureDecision() {
    }

    public MeasureDecision(String projectId, int week, String measureCode, IndicatorCode indicator,
                           MeasureStrategy strategy, String measureText, Decision decision, String reason,
                           ActorRole role, Instant decidedAt) {
        this.projectId = projectId;
        this.week = week;
        this.measureCode = measureCode;
        this.indicator = indicator;
        this.strategy = strategy;
        this.measureText = measureText;
        this.decision = decision;
        this.reason = reason;
        this.role = role;
        this.decidedAt = decidedAt;
    }

    public Long getId() {
        return id;
    }

    public String getProjectId() {
        return projectId;
    }

    public int getWeek() {
        return week;
    }

    public String getMeasureCode() {
        return measureCode;
    }

    public IndicatorCode getIndicator() {
        return indicator;
    }

    public MeasureStrategy getStrategy() {
        return strategy;
    }

    public String getMeasureText() {
        return measureText;
    }

    public Decision getDecision() {
        return decision;
    }

    public String getReason() {
        return reason;
    }

    public ActorRole getRole() {
        return role;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
