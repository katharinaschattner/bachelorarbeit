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
 * Verfügbare Stunden einer Rolle im gemeinsamen Pool je Woche (Konzept Abschnitt 3).
 * <p>
 * Umsetzung TA-02 und TA-10 (Rollenebene, keine Personen). Fehlende Werte werden wie bei den
 * Wochenständen fortgeschrieben bzw. als unbekannt ({@code null}) geführt (TA-03, FA-21).
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"role", "week"}))
public class RoleCapacity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private Role role;

    private int week;

    /** Verfügbare Stunden des gesamten Rollenpools; {@code null} bedeutet „unbekannt“. */
    private Double availableHours;

    /** Datenqualitätsbefund, falls der Wert ersetzt oder unbekannt ist, sonst {@code null}. */
    @Enumerated(EnumType.STRING)
    private QualityIssueType qualityIssue;

    @Column(length = 500)
    private String qualityMessage;

    private String dataSource;

    private Instant importedAt;

    protected RoleCapacity() {
    }

    public RoleCapacity(Role role, int week, Double availableHours, QualityIssueType qualityIssue,
                        String qualityMessage, String dataSource, Instant importedAt) {
        this.role = role;
        this.week = week;
        this.availableHours = availableHours;
        this.qualityIssue = qualityIssue;
        this.qualityMessage = qualityMessage;
        this.dataSource = dataSource;
        this.importedAt = importedAt;
    }

    public Long getId() {
        return id;
    }

    public Role getRole() {
        return role;
    }

    public int getWeek() {
        return week;
    }

    public Double getAvailableHours() {
        return availableHours;
    }

    public QualityIssueType getQualityIssue() {
        return qualityIssue;
    }

    public String getQualityMessage() {
        return qualityMessage;
    }

    public String getDataSource() {
        return dataSource;
    }

    public Instant getImportedAt() {
        return importedAt;
    }
}
