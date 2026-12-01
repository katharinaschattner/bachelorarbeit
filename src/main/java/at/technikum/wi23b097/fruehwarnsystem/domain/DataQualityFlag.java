package at.technikum.wi23b097.fruehwarnsystem.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * Datenqualitätsbefund zu einem Messwert eines Wochenstands.
 * <p>
 * Umsetzung FA-21 und TA-03: Je Bewertung ist nachvollziehbar, welche Werte ersetzt oder unbekannt waren
 * und warum (fehlend, ungültig, unplausibel – mit ursprünglichem Wert).
 */
@Embeddable
public class DataQualityFlag {

    @Enumerated(EnumType.STRING)
    private SnapshotField field;

    @Enumerated(EnumType.STRING)
    private QualityIssueType type;

    @Column(length = 500)
    private String message;

    protected DataQualityFlag() {
    }

    public DataQualityFlag(SnapshotField field, QualityIssueType type, String message) {
        this.field = field;
        this.type = type;
        this.message = message;
    }

    public SnapshotField getField() {
        return field;
    }

    public QualityIssueType getType() {
        return type;
    }

    public String getMessage() {
        return message;
    }

    @Override
    public String toString() {
        return field.getLabel() + " " + type.getLabel() + ": " + message;
    }
}
