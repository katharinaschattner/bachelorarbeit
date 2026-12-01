package at.technikum.wi23b097.fruehwarnsystem.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * Merkt sich, dass für eine Projektwoche bereits Alerts ausgewertet wurden.
 * <p>
 * Umsetzung FA-04 (festgelegt 2026-10-26): Für jede Projektwoche entstehen Alerts genau einmal, mit der dann gültigen
 * Konfiguration. Ein erneuter Import bereits ausgewerteter Wochen erzeugt keine rückwirkenden Alerts; nach einer
 * Konfigurationsänderung wird nur die aktuellste Woche erneut ausgewertet.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"projectId", "week"}))
public class AlertEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String projectId;
    private int week;
    private Instant evaluatedAt;
    private Long configVersionId;

    protected AlertEvaluation() {
    }

    public AlertEvaluation(String projectId, int week, Instant evaluatedAt, Long configVersionId) {
        this.projectId = projectId;
        this.week = week;
        this.evaluatedAt = evaluatedAt;
        this.configVersionId = configVersionId;
    }

    public String getProjectId() {
        return projectId;
    }

    public int getWeek() {
        return week;
    }

    public Instant getEvaluatedAt() {
        return evaluatedAt;
    }

    public Long getConfigVersionId() {
        return configVersionId;
    }
}
