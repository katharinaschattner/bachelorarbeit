package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.data.CsvImportService;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratorSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailService.ProjectDetail;
import at.technikum.wi23b097.fruehwarnsystem.scoring.FactorContribution;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelTrainingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Projektdetail aus dem gespeicherten Stand; Erklärung passt exakt zur gespeicherten Bewertung (FA-06, FA-13); KI-Prognose
 * und Angaben zur aktiven Modellversion (TA-04).
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:detailtest")
class ProjectDetailServiceTest {

    @Autowired
    private ProjectDetailService service;
    @Autowired
    private ModelTrainingService modelService;
    @Autowired
    private CsvImportService importService;
    @Autowired
    private AiModelService aiModelService;

    @Test
    void detailMatchesStoredAssessmentAndContainsAllSections() throws IOException {
        Path directory = Files.createTempDirectory("detail");
        new SyntheticDataService(GeneratorSettings.defaults()).generate(directory);
        modelService.ensureCurrentModel(directory.resolve("historical"));
        importService.importDirectory(directory.resolve("portfolio"));

        ProjectDetail detail = service.load("P009", 20).orElseThrow();

        assertThat(detail.week()).isEqualTo(20);
        assertThat(detail.risk().score()).isCloseTo(detail.assessment().getScore(), within(1e-9));
        assertThat(detail.risk().intercept() + detail.risk().contributions().stream()
                .mapToDouble(FactorContribution::contribution).sum()).isCloseTo(detail.assessment().getLogit(), within(1e-9));
        assertThat(detail.history()).hasSizeGreaterThan(1).last()
                .satisfies(point -> assertThat(point.week()).isEqualTo(20));
        assertThat(detail.topFactors()).hasSizeLessThanOrEqualTo(5);
        assertThat(detail.allFactors()).hasSize(8);
        assertThat(detail.indicators()).hasSize(8);
        assertThat(detail.explanation()).contains("Risikowert");
        assertThat(detail.historyChart()).contains("\"type\":\"line\"");
        assertThat(detail.factorChart()).contains("\"indexAxis\":\"y\"");
        assertThat(detail.alerts()).allSatisfy(alert -> assertThat(alert.getWeek()).isLessThanOrEqualTo(20));

        // KI-Prognose: gleiche Grenzen wie die gespeicherte Warnstufe, höchstens zwei erhöhende Treiber
        assertThat(detail.forecast().level()).isEqualTo(AiForecast.ForecastLevel.of(detail.assessment().getLevel()));
        assertThat(detail.forecast().horizonWeeks()).isEqualTo(4);
        assertThat(detail.forecast().drivers()).hasSizeLessThanOrEqualTo(2)
                .allSatisfy(driver -> assertThat(driver.points()).isPositive());
        if (!detail.assessment().isTrend()) {
            assertThat(detail.forecast().weeksToRed()).isNull();
        }
        // geschichtete Aufteilung je Szenario: etwa 70 % Training, Rest Test
        assertThat(detail.modelInfo().totalProjects()).isEqualTo(300);
        assertThat(detail.modelInfo().trainingProjects()).isBetween(205, 215);
        // Maßnahmenvorschläge: P009 ist in Woche 20 Gelb → nur Einträge ab Gelb zu den Treibern der Karte
        assertThat(detail.measures().level()).isEqualTo(detail.assessment().getLevel());
        assertThat(detail.measures().suggestions()).isNotEmpty().allSatisfy(suggestion -> {
            assertThat(suggestion.entry().appliesAt(detail.assessment().getLevel())).isTrue();
            assertThat(suggestion.decided()).isFalse();
        });
        assertThat(detail.measures().suggestions().stream().map(suggestion -> suggestion.driverLabel()).distinct())
                .containsExactlyElementsOf(detail.forecast().drivers().stream().map(AiForecast.Driver::label).toList());
        assertThat(aiModelService.activeModel()).hasValueSatisfying(info -> {
            assertThat(info.modelVersionId()).isEqualTo(detail.assessment().getModelVersionId());
            assertThat(info.weights()).hasSize(8);
        });

        int thirdWeek = detail.weeks().get(2);
        assertThat(service.load("P009", thirdWeek).orElseThrow().history()).hasSize(3).allSatisfy(point ->
                assertThat(point.week()).isLessThanOrEqualTo(thirdWeek));
        assertThat(service.load("GIBT-ES-NICHT", null)).isEmpty();
    }
}
