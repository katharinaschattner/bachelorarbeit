package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.GroundTruth;
import at.technikum.wi23b097.fruehwarnsystem.domain.IndicatorParameter;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment.Partition;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Trainiert eine Modellversion auf historischen Projekten und bewertet sie auf den Testprojekten (Konzept 5.2).
 * <p>
 * Umsetzung FA-06, FA-20 (teilw.), TA-04 und TA-05. Ablauf:
 * Aufteilung nach Projekten (geschichtet, 70/30) → Beobachtungen → Standardisierung nur aus den Trainingsdaten →
 * logistische Regression → Gütemaße (AUC; Recall und Precision bei den Schwellen 40 und 70) auf den Testdaten.
 * Die Testdaten werden mit {@link RiskScorer} bewertet, also auf demselben Weg wie im Betrieb.
 * Erhält ein Indikator ein negatives Gewicht, wird eine deutliche Warnung protokolliert (kein Abbruch).
 */
public final class ModelTrainer {

    /** Schwellen der Warnstufen (Konzept Abschnitt 6, Standard), an denen Recall und Precision gemessen werden. */
    public static final double YELLOW_THRESHOLD = 40;
    public static final double RED_THRESHOLD = 70;

    private static final Logger LOG = LoggerFactory.getLogger(ModelTrainer.class);

    /**
     * Version der Indikator- und Trainingslogik. Bei fachlichen Änderungen an Indikatoren, Datenqualitätsregeln
     * oder Training erhöhen, damit beim nächsten Start ein neues Modell trainiert wird (TA-05).
     */
    public static final String LOGIC_VERSION = "6.0";

    /** Trainierte (noch nicht gespeicherte) Modellversion mit den verwendeten Beobachtungen. */
    public record Result(ModelVersion model, List<Observation> training, List<Observation> test) {
    }

    private ModelTrainer() {
    }

    public static Result train(Map<String, List<IndicatorSet>> indicatorsByProject,
                               Map<String, GroundTruth> groundTruth, ModelSettings settings, Instant trainedAt,
                               String dataSource) {
        List<ProjectAssignment> assignments = ProjectSplit.assign(groundTruth, settings.testShare(), settings.seed());
        Set<String> testProjects = assignments.stream()
                .filter(assignment -> assignment.getPartition() == Partition.TEST)
                .map(ProjectAssignment::getProjectId).collect(Collectors.toSet());

        List<Observation> training = new ArrayList<>();
        List<Observation> test = new ArrayList<>();
        for (Observation observation : TrainingDataBuilder.build(indicatorsByProject, groundTruth, settings.horizonWeeks())) {
            (testProjects.contains(observation.projectId()) ? test : training).add(observation);
        }

        Standardizer standardizer = Standardizer.fit(training);
        double[][] x = new double[training.size()][];
        int[] labels = new int[training.size()];
        for (int i = 0; i < training.size(); i++) {
            x[i] = standardizer.z(training.get(i));
            labels[i] = training.get(i).label();
        }
        LogisticRegression.Result regression = LogisticRegression.train(x, labels, settings.learningRate(),
                settings.iterations(), settings.l2Strength());

        List<IndicatorParameter> parameters = new ArrayList<>();
        for (IndicatorCode code : IndicatorCode.values()) {
            int j = code.ordinal();
            parameters.add(new IndicatorParameter(code, regression.weights()[j], standardizer.means()[j],
                    standardizer.standardDeviations()[j], standardizer.imputedCounts()[j]));
        }

        ModelVersion model = new ModelVersion(trainedAt, dataSource, settings.seed(), settings.learningRate(),
                settings.iterations(), settings.l2Strength(), settings.horizonWeeks(), settings.testShare());
        model.setModel(regression.intercept(), parameters, regression.positiveClassWeight(),
                regression.negativeClassWeight());
        List<IndicatorCode> negative = negativeWeights(model);
        if (!negative.isEmpty()) {
            LOG.warn("ACHTUNG: Indikatorgewichte mit negativem Vorzeichen {} – diese Indikatoren würden das Risiko "
                    + "senken, obwohl sie risikoorientiert sind. Erklärungen sind fachlich nicht stimmig; "
                    + "L2-Stärke ({}) und Korrelationen prüfen.", negative, settings.l2Strength());
        }
        model.setAssignments(assignments);
        model.setProvenance(null, LOGIC_VERSION);
        model.setDataCounts(training.size(), countPositives(training), test.size(), countPositives(test));

        double[] scores = new double[test.size()];
        int[] testLabels = new int[test.size()];
        for (int i = 0; i < test.size(); i++) {
            scores[i] = RiskScorer.assess(model, test.get(i).indicators()).score();
            testLabels[i] = test.get(i).label();
        }
        model.setMetrics(ModelMetrics.auc(scores, testLabels),
                ModelMetrics.recall(scores, testLabels, YELLOW_THRESHOLD),
                ModelMetrics.precision(scores, testLabels, YELLOW_THRESHOLD),
                ModelMetrics.recall(scores, testLabels, RED_THRESHOLD),
                ModelMetrics.precision(scores, testLabels, RED_THRESHOLD));
        return new Result(model, training, test);
    }

    /**
     * Indikatoren mit negativem Gewicht. Alle Indikatoren sind risikoorientiert, ein negatives Gewicht wäre fachlich
     * nicht stimmig (ein Warnsignal würde das Risiko senken).
     */
    public static List<IndicatorCode> negativeWeights(ModelVersion model) {
        return model.getParameters().stream().filter(parameter -> parameter.getWeight() < 0)
                .map(IndicatorParameter::getCode).toList();
    }

    private static int countPositives(List<Observation> observations) {
        return (int) observations.stream().filter(observation -> observation.label() == 1).count();
    }
}
