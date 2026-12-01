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
 * Eintrag im Verlauf eines Alerts: Statusänderung oder Kommentar.
 * <p>
 * Umsetzung FA-16 (bestätigen, verwerfen mit Begründung, kommentieren – mehrere Kommentare möglich, wieder öffnen)
 * und TA-10 (nur die Rolle, keine Person). Einträge werden nie geändert oder gelöscht, auch nicht beim Neuimport.
 */
@Entity
public class AlertEvent {

    /** Art der Aktion. */
    public enum Type {
        CONFIRMED("bestätigt"), DISMISSED("verworfen"), REOPENED("wieder geöffnet"), COMMENTED("kommentiert");

        private final String label;

        Type(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long alertId;

    private Instant timestamp;

    @Enumerated(EnumType.STRING)
    private Type type;

    @Enumerated(EnumType.STRING)
    private ActorRole role;

    /** Begründung bzw. Kommentar; bei einer Bestätigung optional. */
    @Column(length = 2000)
    private String text;

    protected AlertEvent() {
    }

    public AlertEvent(Long alertId, Instant timestamp, Type type, ActorRole role, String text) {
        this.alertId = alertId;
        this.timestamp = timestamp;
        this.type = type;
        this.role = role;
        this.text = text;
    }

    public Long getId() {
        return id;
    }

    public Long getAlertId() {
        return alertId;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public Type getType() {
        return type;
    }

    public ActorRole getRole() {
        return role;
    }

    public String getText() {
        return text;
    }
}
