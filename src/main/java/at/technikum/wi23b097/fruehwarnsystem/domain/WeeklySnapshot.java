package at.technikum.wi23b097.fruehwarnsystem.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Wochenstand eines Projekts (eine Zeile je Projekt und Woche, Konzept Abschnitt 3).
 * <p>
 * Umsetzung TA-02 (einheitliches Datenmodell), TA-03 und FA-21: Messwerte sind nach der
 * Datenqualitätsprüfung entweder Originalwerte, fortgeschriebene („ersetzte“) Werte oder {@code null}
 * („unbekannt“). Fehlende Werte werden nie durch 0 ersetzt. Herkunft, Importzeitpunkt und alle
 * Datenqualitätsbefunde werden mitgespeichert.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"projectId", "week"}))
public class WeeklySnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String projectId;

    /** Laufende Woche im Datensatz (1, 2, …), gemeinsam für alle Projekte und Rollenkapazitäten. */
    private int week;

    private Double plannedProgress;
    private Double actualProgress;
    private Double actualCost;
    private Integer openDefects;
    private Integer newDefects;
    private Integer closedDefects;
    private Integer changeRequests;

    /** Benötigte Stunden je Rolle; 0 bedeutet „kein Bedarf“, ein fehlender Eintrag „unbekannt“. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "snapshot_role_demand")
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "role")
    @Column(name = "hours")
    private Map<Role, Double> roleDemand = new EnumMap<>(Role.class);

    /** Eintrag im Risikoregister in dieser Woche (FA-17); {@code null} = nicht gepflegt. */
    @Enumerated(EnumType.STRING)
    private ManualRiskRating manualRiskRating;

    private String dataSource;

    private Instant importedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "snapshot_quality_flag")
    @OrderColumn(name = "position")
    private List<DataQualityFlag> qualityFlags = new ArrayList<>();

    protected WeeklySnapshot() {
    }

    public WeeklySnapshot(String projectId, int week, String dataSource, Instant importedAt) {
        this.projectId = projectId;
        this.week = week;
        this.dataSource = dataSource;
        this.importedAt = importedAt;
    }

    /** Liefert einen Messwert generisch über das Feld; {@code null} bedeutet „unbekannt“. */
    public Double getValue(SnapshotField field) {
        return switch (field) {
            case PLANNED_PROGRESS -> plannedProgress;
            case ACTUAL_PROGRESS -> actualProgress;
            case ACTUAL_COST -> actualCost;
            case OPEN_DEFECTS -> toDouble(openDefects);
            case NEW_DEFECTS -> toDouble(newDefects);
            case CLOSED_DEFECTS -> toDouble(closedDefects);
            case CHANGE_REQUESTS -> toDouble(changeRequests);
            case DEMAND_DEVELOPMENT, DEMAND_TEST, DEMAND_ARCHITECTURE, DEMAND_OPERATIONS ->
                    roleDemand.get(field.getRole());
        };
    }

    /** Setzt einen Messwert generisch über das Feld; {@code null} bedeutet „unbekannt“. */
    public void setValue(SnapshotField field, Double value) {
        switch (field) {
            case PLANNED_PROGRESS -> plannedProgress = value;
            case ACTUAL_PROGRESS -> actualProgress = value;
            case ACTUAL_COST -> actualCost = value;
            case OPEN_DEFECTS -> openDefects = toInteger(value);
            case NEW_DEFECTS -> newDefects = toInteger(value);
            case CLOSED_DEFECTS -> closedDefects = toInteger(value);
            case CHANGE_REQUESTS -> changeRequests = toInteger(value);
            case DEMAND_DEVELOPMENT, DEMAND_TEST, DEMAND_ARCHITECTURE, DEMAND_OPERATIONS -> {
                if (value == null) {
                    roleDemand.remove(field.getRole());
                } else {
                    roleDemand.put(field.getRole(), value);
                }
            }
        }
    }

    public void setManualRiskRating(ManualRiskRating manualRiskRating) {
        this.manualRiskRating = manualRiskRating;
    }

    /** Eintrag im Risikoregister in dieser Woche oder {@code null} („nicht gepflegt“). */
    public ManualRiskRating getManualRiskRating() {
        return manualRiskRating;
    }

    public void addQualityFlag(DataQualityFlag flag) {
        qualityFlags.add(flag);
    }

    /** {@code true}, wenn mindestens ein Messwert unbekannt ist (Grundlage der Datenqualitätswarnung). */
    public boolean hasUnknownValues() {
        return qualityFlags.stream().anyMatch(flag -> flag.getType() == QualityIssueType.UNKNOWN);
    }

    /** Prüft, ob zu einem Feld ein Befund des angegebenen Typs vorliegt. */
    public boolean hasFlag(SnapshotField field, QualityIssueType type) {
        return qualityFlags.stream().anyMatch(flag -> flag.getField() == field && flag.getType() == type);
    }

    private static Double toDouble(Integer value) {
        return value == null ? null : value.doubleValue();
    }

    private static Integer toInteger(Double value) {
        return value == null ? null : (int) Math.round(value);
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

    public Double getPlannedProgress() {
        return plannedProgress;
    }

    public Double getActualProgress() {
        return actualProgress;
    }

    public Double getActualCost() {
        return actualCost;
    }

    public Integer getOpenDefects() {
        return openDefects;
    }

    public Integer getNewDefects() {
        return newDefects;
    }

    public Integer getClosedDefects() {
        return closedDefects;
    }

    public Integer getChangeRequests() {
        return changeRequests;
    }

    public Map<Role, Double> getRoleDemand() {
        return Collections.unmodifiableMap(roleDemand);
    }

    public String getDataSource() {
        return dataSource;
    }

    public Instant getImportedAt() {
        return importedAt;
    }

    public List<DataQualityFlag> getQualityFlags() {
        return Collections.unmodifiableList(qualityFlags);
    }
}
