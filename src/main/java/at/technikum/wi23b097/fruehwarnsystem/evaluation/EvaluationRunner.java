package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.config.ConfigSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;

/**
 * Führt beim Start auf Wunsch Auswertungen aus und schreibt sie nach {@code app.evaluation.output-directory}.
 * <p>
 * Umsetzung TA-11 (Evaluationsmodus):
 * <ul>
 *     <li>{@code --app.evaluation.run=true}: Evaluation H1–H4 und TA-08 über mehrere Seeds
 *     ({@link EvaluationService}), unabhängig von Oberfläche und gespeicherten Daten.</li>
 *     <li>{@code --app.evaluation.l2-comparison=true}: Vergleich der L2-Stärken auf dem historischen Datensatz.</li>
 * </ul>
 */
@Component
@Order(2)
public class EvaluationRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(EvaluationRunner.class);

    private final SyntheticDataService generator;
    private final ModelSettings modelSettings;
    private final ConfigSettings configSettings;
    private final EvaluationSettings evaluationSettings;
    private final Clock clock;
    private final boolean l2Comparison;

    public EvaluationRunner(SyntheticDataService generator, ModelSettings modelSettings, ConfigSettings configSettings,
                            EvaluationSettings evaluationSettings, Clock clock,
                            @Value("${app.evaluation.l2-comparison:false}") boolean l2Comparison) {
        this.generator = generator;
        this.modelSettings = modelSettings;
        this.configSettings = configSettings;
        this.evaluationSettings = evaluationSettings;
        this.clock = clock;
        this.l2Comparison = l2Comparison;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (l2Comparison) {
            if (!generator.historicalExists()) {
                generator.generate();
            }
            Path file = RegularizationComparison.write(generator.historicalDirectory(), modelSettings,
                    evaluationSettings.outputDirectory());
            LOG.info("L2-Vergleich geschrieben: {}", file);
        }
        if (evaluationSettings.run()) {
            LOG.info("Evaluation H1–H4 startet ({} Seeds ab {})", evaluationSettings.seeds(),
                    evaluationSettings.firstSeed());
            List<Path> files = new EvaluationService(evaluationSettings, modelSettings, configSettings, clock).run();
            LOG.info("Evaluation abgeschlossen, {} Dateien geschrieben nach {}", files.size(),
                    evaluationSettings.outputDirectory().toAbsolutePath().normalize());
        }
    }
}
