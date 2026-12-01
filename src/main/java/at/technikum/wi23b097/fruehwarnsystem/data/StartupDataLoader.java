package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.config.ConfigService;
import at.technikum.wi23b097.fruehwarnsystem.scoring.AssessmentService;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelTrainingService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Lädt beim Start der Anwendung Daten, damit das Dashboard sofort etwas anzeigt.
 * <p>
 * Umsetzung TA-01, TA-05, TA-11 und FA-01. Ablauf und Steuerung (application.properties oder Startparameter):
 * <ol>
 *     <li>Synthetische Daten erzeugen, wenn sie fehlen oder {@code app.startup.generate-data=true} gesetzt ist
 *     (z. B. {@code ./mvnw spring-boot:run -Pgenerate-data}).</li>
 *     <li>{@code app.startup.train-model=true} (Standard): Passt die neueste Modellversion nicht zu Einstellungen,
 *     Trainingsdaten oder Logikversion (oder gibt es keine), wird eine neue trainiert (TA-05).</li>
 *     <li>Konfigurationsversion aus {@code app.config.*} sicherstellen (TA-05).</li>
 *     <li>{@code app.startup.import-portfolio=true} (Standard): Portfolio importieren; der Import löst die
 *     Neubewertung aus (FA-01). Ohne Import werden die vorhandenen Daten neu bewertet.</li>
 * </ol>
 */
@Component
@Order(1)
public class StartupDataLoader implements ApplicationRunner {

    private final SyntheticDataService generator;
    private final CsvImportService importService;
    private final ModelTrainingService modelTrainingService;
    private final ConfigService configService;
    private final AssessmentService assessmentService;
    private final boolean generateData;
    private final boolean importPortfolio;
    private final boolean trainModel;

    public StartupDataLoader(SyntheticDataService generator, CsvImportService importService,
                             ModelTrainingService modelTrainingService, ConfigService configService,
                             AssessmentService assessmentService,
                             @Value("${app.startup.generate-data:false}") boolean generateData,
                             @Value("${app.startup.import-portfolio:true}") boolean importPortfolio,
                             @Value("${app.startup.train-model:true}") boolean trainModel) {
        this.generator = generator;
        this.importService = importService;
        this.modelTrainingService = modelTrainingService;
        this.configService = configService;
        this.assessmentService = assessmentService;
        this.generateData = generateData;
        this.importPortfolio = importPortfolio;
        this.trainModel = trainModel;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean filesMissing = (importPortfolio && !generator.portfolioExists())
                || (trainModel && !generator.historicalExists());
        if (generateData || filesMissing) {
            generator.generate();
        }
        if (trainModel) {
            modelTrainingService.ensureCurrentModel(generator.historicalDirectory());
        }
        configService.ensureCurrentConfig();
        if (importPortfolio) {
            importService.importDirectory(generator.portfolioDirectory());
        } else {
            assessmentService.reassessAll();
        }
    }
}
