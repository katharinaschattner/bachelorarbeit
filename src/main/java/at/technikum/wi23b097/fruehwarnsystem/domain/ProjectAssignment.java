package at.technikum.wi23b097.fruehwarnsystem.domain;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * Zuordnung eines historischen Projekts zu Trainings- oder Testdaten einer Modellversion.
 * <p>
 * Umsetzung FA-20 (teilw.) und TA-11: H3 wird ausschließlich auf den Testprojekten ausgewertet
 * (Konzept Abschnitt 10), daher wird die Zuordnung mit der Modellversion gespeichert.
 */
@Embeddable
public class ProjectAssignment {

    /** Teil der Daten, dem ein Projekt zugeordnet ist. */
    public enum Partition {
        TRAINING, TEST
    }

    private String projectId;

    /** Szenario laut Grundwahrheit (Grundlage der Schichtung). */
    private String scenario;

    @Enumerated(EnumType.STRING)
    private Partition partition;

    protected ProjectAssignment() {
    }

    public ProjectAssignment(String projectId, String scenario, Partition partition) {
        this.projectId = projectId;
        this.scenario = scenario;
        this.partition = partition;
    }

    public String getProjectId() {
        return projectId;
    }

    public String getScenario() {
        return scenario;
    }

    public Partition getPartition() {
        return partition;
    }
}
