package at.technikum.wi23b097.fruehwarnsystem.domain;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OrderColumn;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Trainierte Version der logistischen Regression (Konzept 5.2).
 * <p>
 * Umsetzung TA-05 (Versionierung), FA-06 (Reproduzierbarkeit), FA-20 (teilw., Kalibrierung auf historischen
 * synthetischen Projekten) und TA-04: Gespeichert werden alle Größen, die eine Bewertung bestimmen
 * (Achsenabschnitt, Gewichte, Standardisierung), alle Trainingseinstellungen, die Gütemaße auf den Testdaten
 * und die Zuordnung der Projekte zu Training und Test.
 */
@Entity
public class ModelVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Instant trainedAt;
    private String dataSource;

    /** SHA-256 über die Dateien des Trainingsdatensatzes; erkennt geänderte Trainingsdaten. */
    private String trainingDataHash;

    /** Version der Indikator- und Trainingslogik, mit der das Modell entstanden ist. */
    private String logicVersion;

    // Trainingseinstellungen
    private long seed;
    private double learningRate;
    private int iterations;
    private double l2Strength;
    private double positiveClassWeight;
    private double negativeClassWeight;
    private int horizonWeeks;
    private double testShare;

    // Modell
    private double intercept;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "model_indicator_parameter")
    @OrderColumn(name = "position")
    private List<IndicatorParameter> parameters = new ArrayList<>();

    // Datenumfang und Gütemaße (Testdaten)
    private int trainingObservations;
    private int trainingPositives;
    private int testObservations;
    private int testPositives;
    private double auc;
    private double recallAt40;
    private double precisionAt40;
    private double recallAt70;
    private double precisionAt70;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "model_project_assignment")
    @OrderColumn(name = "position")
    private List<ProjectAssignment> assignments = new ArrayList<>();

    protected ModelVersion() {
    }

    public ModelVersion(Instant trainedAt, String dataSource, long seed, double learningRate, int iterations,
                        double l2Strength, int horizonWeeks, double testShare) {
        this.trainedAt = trainedAt;
        this.dataSource = dataSource;
        this.seed = seed;
        this.learningRate = learningRate;
        this.iterations = iterations;
        this.l2Strength = l2Strength;
        this.horizonWeeks = horizonWeeks;
        this.testShare = testShare;
    }

    public void setModel(double intercept, List<IndicatorParameter> parameters, double positiveClassWeight,
                         double negativeClassWeight) {
        this.intercept = intercept;
        this.parameters = new ArrayList<>(parameters);
        this.positiveClassWeight = positiveClassWeight;
        this.negativeClassWeight = negativeClassWeight;
    }

    public void setProvenance(String trainingDataHash, String logicVersion) {
        this.trainingDataHash = trainingDataHash;
        this.logicVersion = logicVersion;
    }

    public void setDataCounts(int trainingObservations, int trainingPositives, int testObservations,
                              int testPositives) {
        this.trainingObservations = trainingObservations;
        this.trainingPositives = trainingPositives;
        this.testObservations = testObservations;
        this.testPositives = testPositives;
    }

    public void setMetrics(double auc, double recallAt40, double precisionAt40, double recallAt70,
                           double precisionAt70) {
        this.auc = auc;
        this.recallAt40 = recallAt40;
        this.precisionAt40 = precisionAt40;
        this.recallAt70 = recallAt70;
        this.precisionAt70 = precisionAt70;
    }

    public void setAssignments(List<ProjectAssignment> assignments) {
        this.assignments = new ArrayList<>(assignments);
    }

    /** Parameter eines Indikators. */
    public IndicatorParameter parameter(IndicatorCode code) {
        return parameters.stream().filter(parameter -> parameter.getCode() == code).findFirst()
                .orElseThrow(() -> new IllegalStateException("Kein Parameter für " + code));
    }

    /** IDs der Projekte einer Partition (z. B. der Testprojekte für H3). */
    public Set<String> projectIds(ProjectAssignment.Partition partition) {
        return assignments.stream().filter(assignment -> assignment.getPartition() == partition)
                .map(ProjectAssignment::getProjectId).collect(Collectors.toCollection(TreeSet::new));
    }

    public Long getId() {
        return id;
    }

    public Instant getTrainedAt() {
        return trainedAt;
    }

    public String getDataSource() {
        return dataSource;
    }

    public String getTrainingDataHash() {
        return trainingDataHash;
    }

    public String getLogicVersion() {
        return logicVersion;
    }

    public long getSeed() {
        return seed;
    }

    public double getLearningRate() {
        return learningRate;
    }

    public int getIterations() {
        return iterations;
    }

    public double getL2Strength() {
        return l2Strength;
    }

    public double getPositiveClassWeight() {
        return positiveClassWeight;
    }

    public double getNegativeClassWeight() {
        return negativeClassWeight;
    }

    public int getHorizonWeeks() {
        return horizonWeeks;
    }

    public double getTestShare() {
        return testShare;
    }

    public double getIntercept() {
        return intercept;
    }

    public List<IndicatorParameter> getParameters() {
        return Collections.unmodifiableList(parameters);
    }

    public int getTrainingObservations() {
        return trainingObservations;
    }

    public int getTrainingPositives() {
        return trainingPositives;
    }

    public int getTestObservations() {
        return testObservations;
    }

    public int getTestPositives() {
        return testPositives;
    }

    public double getAuc() {
        return auc;
    }

    public double getRecallAt40() {
        return recallAt40;
    }

    public double getPrecisionAt40() {
        return precisionAt40;
    }

    public double getRecallAt70() {
        return recallAt70;
    }

    public double getPrecisionAt70() {
        return precisionAt70;
    }

    public List<ProjectAssignment> getAssignments() {
        return Collections.unmodifiableList(assignments);
    }
}
