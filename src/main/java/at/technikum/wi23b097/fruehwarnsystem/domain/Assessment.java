package at.technikum.wi23b097.fruehwarnsystem.domain;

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
 * Gespeicherte Bewertung eines Projekts in einer Woche: Systembewertung und Referenzverfahren nebeneinander.
 * <p>
 * Umsetzung FA-01 (Neubewertung nach Import), FA-03, FA-05 (Trend-Kennzeichen), FA-06/TA-05 (Modell- und
 * Konfigurationsversion je Bewertung), FA-21 (Datenstand und Quelle), TA-03 (Unsicherheit,
 * Datenqualitätswarnung) und TA-11 (Ergebnis des Referenzverfahrens für die Evaluation). Die Erklärung
 * (Beiträge je Indikator) ist aus Wochenständen, Modell- und Konfigurationsversion jederzeit identisch
 * reproduzierbar und wird daher nicht gespeichert.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"projectId", "week"}))
public class Assessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String projectId;
    private int week;
    private Long modelVersionId;
    private Long configVersionId;

    private double score;
    private double logit;

    @Enumerated(EnumType.STRING)
    private WarningLevel level;

    /** Trend-Kennzeichen: anhaltende Verschlechterung (FA-05). */
    private boolean trend;

    /** Mindestens ein Indikator war nicht bewertbar (unbekannt oder zu wenig Historie). */
    private boolean uncertain;

    /** Mindestens ein Indikator war wegen einer Datenlücke unbekannt (TA-03). */
    private boolean dataQualityWarning;

    @Enumerated(EnumType.STRING)
    private ReferenceLevel referenceLevel;

    private String dataSource;
    private Instant importedAt;
    private Instant assessedAt;

    protected Assessment() {
    }

    public Assessment(String projectId, int week, Long modelVersionId, Long configVersionId, double score,
                      double logit, WarningLevel level, boolean trend, boolean uncertain, boolean dataQualityWarning,
                      ReferenceLevel referenceLevel, String dataSource, Instant importedAt, Instant assessedAt) {
        this.projectId = projectId;
        this.week = week;
        this.modelVersionId = modelVersionId;
        this.configVersionId = configVersionId;
        this.score = score;
        this.logit = logit;
        this.level = level;
        this.trend = trend;
        this.uncertain = uncertain;
        this.dataQualityWarning = dataQualityWarning;
        this.referenceLevel = referenceLevel;
        this.dataSource = dataSource;
        this.importedAt = importedAt;
        this.assessedAt = assessedAt;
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

    public Long getModelVersionId() {
        return modelVersionId;
    }

    public Long getConfigVersionId() {
        return configVersionId;
    }

    public double getScore() {
        return score;
    }

    public double getLogit() {
        return logit;
    }

    public WarningLevel getLevel() {
        return level;
    }

    public boolean isTrend() {
        return trend;
    }

    public boolean isUncertain() {
        return uncertain;
    }

    public boolean isDataQualityWarning() {
        return dataQualityWarning;
    }

    public ReferenceLevel getReferenceLevel() {
        return referenceLevel;
    }

    public String getDataSource() {
        return dataSource;
    }

    public Instant getImportedAt() {
        return importedAt;
    }

    public Instant getAssessedAt() {
        return assessedAt;
    }
}
