package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratedDataset.CapacityValue;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratedDataset.GeneratedProject;
import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests des synthetischen Datengenerators: Reproduzierbarkeit, Rahmenwerte, Grundwahrheit (TA-10, TA-11). */
class SyntheticDataServiceTest {

    private static final GeneratorSettings DEFAULTS = GeneratorSettings.defaults();

    private final GeneratedDataset historical = new SyntheticDataService(DEFAULTS).generateDataset(false);
    private final GeneratedDataset portfolio = new SyntheticDataService(DEFAULTS).generateDataset(true);

    @Test
    void sameSeedProducesByteIdenticalFiles(@TempDir Path first, @TempDir Path second) throws IOException {
        new SyntheticDataService(DEFAULTS).generate(first);
        new SyntheticDataService(DEFAULTS).generate(second);

        List<Path> files = listFiles(first);
        assertThat(files).hasSize(10);
        for (Path file : files) {
            assertThat(Files.readAllBytes(second.resolve(first.relativize(file))))
                    .as(file.toString()).isEqualTo(Files.readAllBytes(file));
        }
    }

    @Test
    void changingOnePartOfTheGeneratorDoesNotShiftTheOthers(@TempDir Path base, @TempDir Path moreOutliers,
                                                            @TempDir Path fewerScenarios) throws IOException {
        new SyntheticDataService(DEFAULTS).generate(base);
        new SyntheticDataService(new GeneratorSettings(42, moreOutliers, 300, 25, 20, 0.37, 40, 0.02, 0.05))
                .generate(moreOutliers);
        new SyntheticDataService(new GeneratorSettings(42, fewerScenarios, 300, 25, 20, 0.2, 40, 0.02, 0.005))
                .generate(fewerScenarios);

        for (String file : List.of("projects.csv", "scenarios.csv", "role_capacity.csv")) {
            Path relative = Path.of("historical", file);
            assertThat(Files.readAllLines(moreOutliers.resolve(relative))).as(file)
                    .isEqualTo(Files.readAllLines(base.resolve(relative)));
        }
        assertThat(missingEntries(moreOutliers)).isEqualTo(missingEntries(base));
        // Eckdaten der Projekte hängen nicht vom Szenario-Anteil ab
        Path projects = Path.of("historical", "projects.csv");
        assertThat(Files.readAllLines(fewerScenarios.resolve(projects))).isEqualTo(Files.readAllLines(base.resolve(projects)));
    }

    private static List<String> missingEntries(Path directory) throws IOException {
        return Files.readAllLines(directory.resolve("historical").resolve("injected_errors.csv")).stream()
                .filter(line -> line.contains(";MISSING;")).toList();
    }

    @Test
    void differentSeedProducesDifferentData(@TempDir Path first, @TempDir Path second) throws IOException {
        new SyntheticDataService(DEFAULTS).generate(first);
        new SyntheticDataService(DEFAULTS.withSeed(7)).generate(second);

        Path snapshots = Path.of("historical", "snapshots.csv");
        assertThat(Files.readAllBytes(second.resolve(snapshots))).isNotEqualTo(Files.readAllBytes(first.resolve(snapshots)));
    }

    @Test
    void projectsRespectConceptRangesAndContainNoPersonalData() {
        assertThat(historical.projects()).hasSize(300);
        assertThat(portfolio.projects()).hasSize(25);
        for (GeneratedProject generated : historical.projects()) {
            Project project = generated.project();
            long weeks = ChronoUnit.WEEKS.between(project.getStartDate(), project.getPlannedEndDate().plusDays(3));
            assertThat(weeks).isBetween(16L, 40L);
            assertThat(generated.weeks()).hasSize((int) weeks);
            assertThat(project.getBudget()).isBetween(50_000.0, 800_000.0);
            assertThat(project.getClient()).matches("Kunde [A-T]");
            List<Role> roles = generated.weeks().get(0).roleDemand().entrySet().stream()
                    .filter(entry -> entry.getValue() > 0).map(entry -> entry.getKey()).toList();
            assertThat(roles).contains(Role.DEVELOPMENT).hasSizeBetween(2, 4);
        }
    }

    @Test
    void allScenariosOccurAndProblemCasesAreAboutFortyPercent() {
        assertThat(historical.projects()).extracting(GeneratedProject::scenario).contains(Scenario.values());
        double share = (double) historical.problemCaseCount() / historical.projects().size();
        assertThat(share).isBetween(0.35, 0.45);
        double portfolioShare = (double) portfolio.problemCaseCount() / portfolio.projects().size();
        assertThat(portfolioShare).isBetween(0.25, 0.55);
    }

    @Test
    void criticalWeekIsTheFirstWeekMeetingTheCriticalStateRule() {
        CriticalStateRule rule = CriticalStateRule.DEFAULT;
        for (GeneratedProject generated : historical.projects()) {
            List<WeekValues> weeks = generated.weeks();
            double baseline = CriticalStateRule.defectBaseline(weeks);
            double budget = generated.project().getBudget();
            int start = weeks.get(0).week();
            int firstChecked = start + CriticalStateRule.DEFECT_BASELINE_WEEKS;
            for (WeekValues week : weeks) {
                boolean critical = week.week() >= firstChecked && rule.isCritical(week, budget, baseline);
                if (generated.criticalWeek() == null || week.week() < generated.criticalWeek()) {
                    assertThat(critical).as(generated.project().getId() + " Woche " + week.week()).isFalse();
                } else if (week.week() == generated.criticalWeek()) {
                    assertThat(critical).as(generated.project().getId() + " Woche " + week.week()).isTrue();
                }
            }
        }
    }

    @Test
    void triggerWeekIsSetExactlyForProblemScenarios() {
        for (GeneratedProject generated : historical.projects()) {
            if (generated.scenario() == Scenario.NORMAL) {
                assertThat(generated.triggerWeek()).isNull();
                assertThat(generated.bottleneckWeek()).isNull();
            } else {
                assertThat(generated.triggerWeek()).isNotNull();
            }
            if (generated.scenario() == Scenario.RESOURCE_BOTTLENECK) {
                assertThat(generated.triggerWeek()).isEqualTo(generated.bottleneckWeek());
            }
        }
    }

    @Test
    void neverCriticalProblemProjectsAreReportedAsAffectedNotCritical() {
        assertThat(historical.affectedNotCriticalCount()).isPositive();
        for (GeneratedProject generated : historical.projects()) {
            assertThat(generated.isProblemCase() && generated.isAffectedNotCritical()).isFalse();
        }
    }

    @Test
    void bottleneckOverloadsTheRolePool() {
        GeneratedProject affected = portfolio.projects().stream()
                .filter(project -> project.scenario() == Scenario.RESOURCE_BOTTLENECK).findFirst().orElseThrow();
        Role role = affected.bottleneckRole();
        int week = affected.bottleneckWeek();

        double demand = portfolio.projects().stream()
                .flatMap(project -> project.weeks().stream())
                .filter(values -> values.week() == week)
                .mapToDouble(values -> values.roleDemand().get(role)).sum();
        double capacity = portfolio.capacities().stream()
                .filter(value -> value.role() == role && value.week() == week)
                .mapToDouble(CapacityValue::availableHours).findFirst().orElseThrow();
        assertThat(demand / capacity).isGreaterThan(1.0);
    }

    @Test
    void portfolioBottleneckHitsOnlyTheSpecialistRoleAndPartOfThePortfolio() {
        List<GeneratedProject> affected = portfolio.projects().stream()
                .filter(project -> project.bottleneckWeek() != null).toList();
        long normal = portfolio.projects().stream().filter(project -> project.scenario() == Scenario.NORMAL).count();

        assertThat(affected).hasSizeBetween(6, 9)
                .allSatisfy(project -> assertThat(project.bottleneckRole()).isEqualTo(Role.ARCHITECTURE));
        assertThat(normal).isGreaterThanOrEqualTo(10);
    }

    @Test
    void registerEntriesFollowTheStateWithDelayAndAreSometimesNotMaintained() {
        long weeks = 0;
        long missing = 0;
        long high = 0;
        for (GeneratedProject generated : historical.projects()) {
            assertThat(generated.manualRatings()).hasSameSizeAs(generated.weeks());
            for (ManualRiskRating rating : generated.manualRatings()) {
                weeks++;
                if (rating == null) {
                    missing++;
                } else if (rating == ManualRiskRating.HIGH) {
                    high++;
                }
            }
        }
        assertThat((double) missing / weeks).isBetween(0.13, 0.17);
        assertThat(high).isPositive();
        // In der ersten Woche nach criticalWeek + 2 Wochen Verzug steht das Register meist auf „hoch“
        long highAfterCritical = historical.projects().stream()
                .filter(p -> p.criticalWeek() != null && p.criticalWeek() + 2 <= p.weeks().getLast().week())
                .filter(p -> p.manualRatings().get(p.criticalWeek() + 2 - p.weeks().getFirst().week()) == ManualRiskRating.HIGH)
                .count();
        long criticalWithRoom = historical.projects().stream()
                .filter(p -> p.criticalWeek() != null && p.criticalWeek() + 2 <= p.weeks().getLast().week()).count();
        assertThat((double) highAfterCritical / criticalWithRoom).isGreaterThan(0.5);
    }

    @Test
    void portfolioCoversTheObservedWeeksOnly() {
        assertThat(portfolio.lastWeek()).isEqualTo(20);
        assertThat(portfolio.capacities()).hasSize(20 * Role.values().length);
        for (GeneratedProject generated : portfolio.projects()) {
            assertThat(generated.weeksUntil(20)).isNotEmpty()
                    .allSatisfy(week -> assertThat(week.week()).isBetween(1, 20));
        }
    }

    private static List<Path> listFiles(Path directory) throws IOException {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(Files::isRegularFile).sorted().toList();
        }
    }
}
