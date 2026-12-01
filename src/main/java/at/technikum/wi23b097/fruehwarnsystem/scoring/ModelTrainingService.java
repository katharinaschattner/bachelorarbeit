package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.audit.AuditService;
import at.technikum.wi23b097.fruehwarnsystem.data.CsvDatasetReader;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GroundTruth;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersionRepository;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCalculator;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Trainiert Modellversionen auf dem historischen Datensatz und stellt die aktuelle Modellversion bereit.
 * <p>
 * Umsetzung FA-20 (teilw.), TA-05 und FA-06. Der historische Datensatz wird mit denselben Prüfregeln gelesen
 * wie beim Import ({@link CsvDatasetReader}), aber nicht in die Datenbank übernommen; dort liegt das aktuelle
 * Portfolio.
 */
@Service
public class ModelTrainingService {

    private static final Logger LOG = LoggerFactory.getLogger(ModelTrainingService.class);

    private final ModelVersionRepository repository;
    private final ModelSettings settings;
    private final Clock clock;
    private final AuditService auditService;

    public ModelTrainingService(ModelVersionRepository repository, ModelSettings settings, Clock clock,
                                AuditService auditService) {
        this.repository = repository;
        this.settings = settings;
        this.clock = clock;
        this.auditService = auditService;
    }

    /**
     * Stellt sicher, dass die neueste Modellversion zu den aktuellen Einstellungen ({@code app.model.*}), den
     * aktuellen Trainingsdaten und der aktuellen Logikversion passt; sonst wird eine neue Version trainiert. Alte
     * Versionen bleiben erhalten (TA-05). So kann kein veraltetes Modell unbemerkt weiterlaufen.
     *
     * @return die aktuelle Modellversion und ob sie neu trainiert wurde
     */
    @Transactional
    public CurrentModel ensureCurrentModel(Path historicalDirectory) {
        String hash = TrainingDataFingerprint.of(historicalDirectory);
        Optional<ModelVersion> latest = repository.findTopByOrderByIdDesc();
        if (latest.isPresent()) {
            List<String> differences = differences(latest.get(), settings, hash);
            if (differences.isEmpty()) {
                return new CurrentModel(latest.get(), false);
            }
            LOG.info("Modellversion {} ist veraltet ({}) – neue Version wird trainiert",
                    latest.get().getId(), String.join(", ", differences));
        }
        return new CurrentModel(train(historicalDirectory), true);
    }

    /** Aktuelle Modellversion und ob sie gerade neu trainiert wurde. */
    public record CurrentModel(ModelVersion model, boolean newlyTrained) {
    }

    /** Abweichungen einer Modellversion von Einstellungen, Trainingsdaten und Logikversion (leer = aktuell). */
    static List<String> differences(ModelVersion model, ModelSettings settings, String trainingDataHash) {
        List<String> differences = new ArrayList<>();
        if (model.getSeed() != settings.seed()) {
            differences.add("Seed");
        }
        if (model.getLearningRate() != settings.learningRate()) {
            differences.add("Lernrate");
        }
        if (model.getIterations() != settings.iterations()) {
            differences.add("Iterationen");
        }
        if (model.getL2Strength() != settings.l2Strength()) {
            differences.add("L2-Stärke");
        }
        if (model.getHorizonWeeks() != settings.horizonWeeks()) {
            differences.add("Horizont");
        }
        if (model.getTestShare() != settings.testShare()) {
            differences.add("Testanteil");
        }
        if (!trainingDataHash.equals(model.getTrainingDataHash())) {
            differences.add("Trainingsdaten");
        }
        if (!ModelTrainer.LOGIC_VERSION.equals(model.getLogicVersion())) {
            differences.add("Logikversion");
        }
        return differences;
    }

    /** Trainiert eine neue Modellversion auf dem historischen Datensatz im angegebenen Verzeichnis. */
    @Transactional
    public ModelVersion train(Path historicalDirectory) {
        CsvDatasetReader.Dataset dataset = CsvDatasetReader.readDirectory(historicalDirectory, clock.instant());
        Map<String, List<IndicatorSet>> indicators = IndicatorCalculator.calculateDataset(dataset.projects(),
                dataset.snapshots(), dataset.capacities());
        Map<String, GroundTruth> groundTruth = GroundTruth.read(historicalDirectory);
        ModelVersion model = ModelTrainer.train(indicators, groundTruth, settings, clock.instant(),
                historicalDirectory.toString()).model();
        model.setProvenance(TrainingDataFingerprint.of(historicalDirectory), ModelTrainer.LOGIC_VERSION);
        ModelVersion saved = repository.save(model);
        auditService.log(AuditEntry.Category.MODEL, "Modellversion " + saved.getId(), String.format(Locale.ROOT,
                "Modellversion %d trainiert (L2 %s, Lernrate %s, %d Iterationen, Daten %s, Logik %s); AUC %.3f",
                saved.getId(), saved.getL2Strength(), saved.getLearningRate(), saved.getIterations(),
                saved.getTrainingDataHash().substring(0, 12), saved.getLogicVersion(), saved.getAuc()));
        LOG.info("Modellversion {} trainiert: {} Trainings-, {} Testbeobachtungen; AUC {}, Recall/Precision bei 70: {}/{}",
                saved.getId(), saved.getTrainingObservations(), saved.getTestObservations(),
                String.format("%.3f", saved.getAuc()), String.format("%.2f", saved.getRecallAt70()),
                String.format("%.2f", saved.getPrecisionAt70()));
        return saved;
    }

    /** Zuletzt trainierte Modellversion. */
    @Transactional(readOnly = true)
    public Optional<ModelVersion> currentModel() {
        return repository.findTopByOrderByIdDesc();
    }
}
