package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.CriticalStateRule;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment.Partition;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Angaben zu einer Modellversion für die Ansicht „So arbeitet die KI“ und die Karte „KI-Prognose“.
 * <p>
 * Umsetzung TA-04 (interpretierbares Modell offengelegt), TA-05 (Modellversion und Trainingsdatum) und FA-10
 * (fachliche Bezeichnungen). Alle Werte stammen aus der {@link ModelVersion}; nur die Definition des kritischen
 * Zustands (Zielgröße) kommt aus {@link CriticalStateRule}, mit der die Trainingsdaten erzeugt werden.
 *
 * @param trainingProjects     Projekte, aus denen das Modell gelernt hat
 * @param testProjects         Projekte, an denen es geprüft wurde
 * @param trainingObservations Projektwochen im Training
 * @param testObservations     Projektwochen im Test
 * @param auc                  AUC auf den Testprojekten
 * @param weights              gelernte Gewichte, absteigend sortiert
 * @param weightChart          Chart.js-Konfiguration der Gewichte als Balken
 */
public record AiModelInfo(long modelVersionId, Instant trainedAt, String dataSource, long seed, int trainingProjects,
                          int testProjects, int trainingObservations, int testObservations, int horizonWeeks,
                          double learningRate, int iterations, double l2Strength, double auc, List<Weight> weights,
                          String weightChart) {

    /** Gelerntes Gewicht eines Indikators mit fachlicher Bezeichnung. */
    public record Weight(IndicatorCode code, String name, double weight) {
    }

    public static AiModelInfo of(ModelVersion model) {
        List<Weight> weights = model.getParameters().stream()
                .map(parameter -> new Weight(parameter.getCode(), parameter.getCode().getName(), parameter.getWeight()))
                .sorted(Comparator.comparingDouble((Weight weight) -> -weight.weight()).thenComparing(Weight::code))
                .toList();
        return new AiModelInfo(model.getId() == null ? 0 : model.getId(), model.getTrainedAt(), model.getDataSource(),
                model.getSeed(), model.projectIds(Partition.TRAINING).size(), model.projectIds(Partition.TEST).size(),
                model.getTrainingObservations(), model.getTestObservations(), model.getHorizonWeeks(),
                model.getLearningRate(), model.getIterations(), model.getL2Strength(), model.getAuc(), weights,
                ChartConfigs.modelWeights(weights));
    }

    /** Alle abgeschlossenen Projekte des Trainingsdatensatzes (Training und Test). */
    public int totalProjects() {
        return trainingProjects + testProjects;
    }

    /** Zielgröße des Modells in Worten, z. B. „Wird das Projekt in den nächsten 1–4 Wochen kritisch?“. */
    public String targetQuestion() {
        return "Wird das Projekt in den nächsten 1–" + horizonWeeks + " Wochen kritisch?";
    }

    /** Definition des kritischen Zustands mit den Schwellen aus {@link CriticalStateRule#DEFAULT}. */
    public static String criticalDefinition() {
        CriticalStateRule rule = CriticalStateRule.DEFAULT;
        return String.format(Locale.GERMANY, "Kritisch heißt: %s unter %.2f oder %s unter %.2f oder %s über %.1f "
                        + "(offene Fehler im Verhältnis zu den ersten %d Projektwochen).", IndicatorCode.SPI.getName(),
                rule.spiThreshold(), IndicatorCode.CPI.getName(), rule.cpiThreshold(),
                IndicatorCode.DEFECT_BACKLOG.getName(), rule.defectBacklogThreshold(),
                CriticalStateRule.DEFECT_BASELINE_WEEKS);
    }

    /** Hinweis unter der Karte „KI-Prognose“ mit den Projektzahlen dieser Modellversion. */
    public String forecastFootnote() {
        return "Prognose eines Modells, das aus " + trainingProjects + " abgeschlossenen Projekten gelernt hat und an "
                + testProjects + " weiteren geprüft wurde. Die Entscheidung über Maßnahmen liegt bei Ihnen.";
    }
}
