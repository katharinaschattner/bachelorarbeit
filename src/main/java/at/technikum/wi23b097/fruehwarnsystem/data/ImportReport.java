package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Ergebnis eines CSV-Imports: Datenstand, Quelle, Mengen und alle Datenqualitätsbefunde.
 * <p>
 * Umsetzung TA-01, TA-03 und FA-21.
 */
public class ImportReport {

    private final String source;
    private final Instant importedAt;
    private final List<ImportIssue> issues = new ArrayList<>();
    private final Map<QualityIssueType, Integer> valueIssueCounts = new EnumMap<>(QualityIssueType.class);
    private int implausibleCount;
    private int projectCount;
    private int snapshotCount;
    private int capacityCount;

    public ImportReport(String source, Instant importedAt) {
        this.source = source;
        this.importedAt = importedAt;
    }

    public void addError(String file, int line, String message) {
        issues.add(new ImportIssue(ImportIssue.Severity.ERROR, file, line, message));
    }

    public void addWarning(String file, int line, String message) {
        issues.add(new ImportIssue(ImportIssue.Severity.WARNING, file, line, message));
    }

    /** Zählt einen Befund zu einem einzelnen Wert (ersetzt, unbekannt). */
    public void countValueIssue(QualityIssueType type) {
        valueIssueCounts.merge(type, 1, Integer::sum);
    }

    /** Zählt einen als unplausibel verworfenen Wert (er ist zusätzlich als ersetzt bzw. unbekannt gezählt). */
    public void countImplausible() {
        implausibleCount++;
    }

    public int getImplausibleCount() {
        return implausibleCount;
    }

    void setCounts(int projectCount, int snapshotCount, int capacityCount) {
        this.projectCount = projectCount;
        this.snapshotCount = snapshotCount;
        this.capacityCount = capacityCount;
    }

    public String getSource() {
        return source;
    }

    public Instant getImportedAt() {
        return importedAt;
    }

    public List<ImportIssue> getIssues() {
        return Collections.unmodifiableList(issues);
    }

    public long getErrorCount() {
        return issues.stream().filter(issue -> issue.severity() == ImportIssue.Severity.ERROR).count();
    }

    public int getValueIssueCount(QualityIssueType type) {
        return valueIssueCounts.getOrDefault(type, 0);
    }

    public int getProjectCount() {
        return projectCount;
    }

    public int getSnapshotCount() {
        return snapshotCount;
    }

    public int getCapacityCount() {
        return capacityCount;
    }

    /** Kurzfassung für Log und Oberfläche. */
    public String summary() {
        return String.format("Import aus %s: %d Projekte, %d Wochenstände, %d Rollenkapazitäten; "
                        + "%d Werte ersetzt, %d unbekannt (darunter %d unplausibel verworfen); %d Fehler, %d Warnungen",
                source, projectCount, snapshotCount, capacityCount,
                getValueIssueCount(QualityIssueType.REPLACED), getValueIssueCount(QualityIssueType.UNKNOWN),
                implausibleCount,
                getErrorCount(), issues.size() - getErrorCount());
    }
}
