package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.data.CsvImportService;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratorSettings;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.SyntheticDataService;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.PortfolioService.PortfolioOverview;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelTrainingService;
import at.technikum.wi23b097.fruehwarnsystem.ui.PortfolioView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** Portfolio-Daten je Woche aus dem gespeicherten Stand (FA-12, FA-14, FA-21, TA-05). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:portfoliotest")
class PortfolioServiceTest {

    private static Path directory;

    @Autowired
    private PortfolioService service;
    @Autowired
    private ModelTrainingService modelService;
    @Autowired
    private CsvImportService importService;

    @BeforeAll
    static void generate() throws IOException {
        directory = Files.createTempDirectory("portfolio");
        new SyntheticDataService(GeneratorSettings.defaults()).generate(directory);
    }

    @Test
    void loadsLatestOrChosenWeekWithRowsRoleLoadsAndVersions() {
        modelService.ensureCurrentModel(directory.resolve("historical"));
        importService.importDirectory(directory.resolve("portfolio"));

        PortfolioOverview latest = service.load(null).orElseThrow();
        assertThat(latest.week()).isEqualTo(20);
        assertThat(latest.weeks()).startsWith(1).endsWith(20);
        assertThat(latest.rows()).isNotEmpty().isSortedAccordingTo((a, b) -> Double.compare(b.score(), a.score()));
        assertThat(latest.levelCounts().values().stream().mapToLong(Long::longValue).sum()).isEqualTo(latest.rows().size());
        assertThat(latest.roleLoads()).extracting(RoleLoadRow::role).containsExactly(Role.values());
        assertThat(latest.modelVersionId()).isNotNull();
        assertThat(latest.calendar().label(20)).isEqualTo("KW 21/2026");
        // Kachel: nur Projekte dieser Woche; insgesamt offen wie in der Navigation
        assertThat(latest.openAlerts()).isEqualTo(latest.rows().stream().mapToLong(ProjectRow::openAlerts).sum());
        assertThat(latest.totalOpenAlerts()).isGreaterThanOrEqualTo(latest.openAlerts());

        PortfolioOverview week5 = service.load(5).orElseThrow();
        assertThat(week5.week()).isEqualTo(5);
        assertThat(week5.rows()).allSatisfy(row -> assertThat(row.projectWeek()).isBetween(1, 5));
        assertThat(service.load(999).orElseThrow().week()).isEqualTo(20);

        assertThatCode(() -> new PortfolioView(service)).doesNotThrowAnyException();
    }
}
