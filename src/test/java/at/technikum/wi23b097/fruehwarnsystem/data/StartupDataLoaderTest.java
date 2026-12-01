package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacityRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshotRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Beim Start werden fehlende Portfoliodaten erzeugt und automatisch importiert (TA-01, TA-11). */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:startuptest",
        "app.startup.import-portfolio=true"})
class StartupDataLoaderTest {

    private static Path outputDirectory;

    @DynamicPropertySource
    static void outputDirectory(DynamicPropertyRegistry registry) throws IOException {
        outputDirectory = Files.createTempDirectory("startup");
        registry.add("app.generator.output-directory", outputDirectory::toString);
    }

    @Autowired
    private ProjectRepository projectRepository;
    @Autowired
    private WeeklySnapshotRepository snapshotRepository;
    @Autowired
    private RoleCapacityRepository capacityRepository;

    @Test
    void portfolioIsGeneratedAndImportedOnStartup() {
        assertThat(outputDirectory.resolve("portfolio/projects.csv")).exists();
        assertThat(outputDirectory.resolve("historical/projects.csv")).exists();
        assertThat(projectRepository.count()).isEqualTo(25);
        assertThat(snapshotRepository.count()).isPositive();
        assertThat(capacityRepository.count()).isEqualTo(80);
    }
}
