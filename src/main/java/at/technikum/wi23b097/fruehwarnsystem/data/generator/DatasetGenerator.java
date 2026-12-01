package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratedDataset.CapacityValue;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.GeneratedDataset.GeneratedProject;
import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Erzeugt einen fehlerfreien synthetischen Datensatz mit Grundwahrheit (Konzept Abschnitt 7).
 * <p>
 * Umsetzung TA-10 und TA-11. Jeder Schritt zieht aus einem eigenen Zufallsstrom ({@link RandomStream}), Bedarf,
 * Simulation und Register zusätzlich je Projekt. Ablauf:
 * Projekte planen → Stundenbedarf je Rolle → Rollenpool und Kapazitätseinbrüche → Fehlbedarf verteilen →
 * Wochenverläufe simulieren → Grundwahrheit und manuelle Einschätzung bestimmen.
 */
final class DatasetGenerator {

    private DatasetGenerator() {
    }

    static GeneratedDataset generate(DatasetSpec spec, GeneratorSettings settings) {
        List<ProjectPlan> plans = ProjectPlanner.plan(spec, settings);
        for (int i = 0; i < plans.size(); i++) {
            plans.get(i).demand = drawDemand(plans.get(i), RandomSource.derived(spec.seed(), RandomStream.DEMAND, i + 1));
        }
        ResourcePool pool = ResourcePool.build(plans, spec);
        pool.allocate(plans);

        int lastWeek = spec.observedWeeks() > 0 ? spec.observedWeeks() : pool.horizon();
        List<GeneratedProject> projects = new ArrayList<>();
        for (int i = 0; i < plans.size(); i++) {
            ProjectPlan plan = plans.get(i);
            if (plan.scenario == Scenario.NORMAL && plan.bottleneckWeek != null) {
                plan.scenario = Scenario.RESOURCE_BOTTLENECK;
            }
            List<WeekValues> weeks = ProjectSimulator.simulate(plan,
                    RandomSource.derived(spec.seed(), RandomStream.SIMULATION, i + 1));
            projects.add(toGeneratedProject(plan, weeks, spec.baseDate(),
                    RandomSource.derived(spec.seed(), RandomStream.REGISTER, i + 1)));
        }

        List<CapacityValue> capacities = new ArrayList<>();
        for (Role role : Role.values()) {
            for (int week = 1; week <= Math.min(lastWeek, pool.horizon()); week++) {
                capacities.add(new CapacityValue(role, week, pool.capacity(role, week)));
            }
        }
        return new GeneratedDataset(spec.name(), projects, capacities, lastWeek);
    }

    /** Benötigte Stunden je Projektwoche und Rolle: Plan · Rollenanteil · Rauschen (±5 %), auf 0,1 h gerundet. */
    private static double[][] drawDemand(ProjectPlan plan, RandomSource random) {
        double[][] demand = new double[plan.duration][Role.values().length];
        for (int k = 0; k < plan.duration; k++) {
            for (Role role : Role.values()) {
                Double share = plan.roleMix.get(role);
                if (share != null) {
                    double hours = plan.weeklyHours * share * Math.max(0, random.gaussian(1, 0.05));
                    demand[k][role.ordinal()] = Math.round(hours * 10) / 10.0;
                }
            }
        }
        return demand;
    }

    private static GeneratedProject toGeneratedProject(ProjectPlan plan, List<WeekValues> weeks, LocalDate baseDate,
                                                       RandomSource registerRandom) {
        Integer criticalProjectWeek = CriticalStateRule.DEFAULT.firstCriticalProjectWeek(weeks, plan.budget);
        Integer criticalWeek = criticalProjectWeek == null ? null : plan.startWeek + criticalProjectWeek - 1;
        Integer triggerWeek = plan.scenario == Scenario.RESOURCE_BOTTLENECK ? plan.bottleneckWeek : plan.triggerWeek();

        LocalDate startDate = baseDate.plusWeeks(plan.startWeek - 1L);
        LocalDate plannedEndDate = startDate.plusWeeks(plan.duration).minusDays(3);
        Project project = new Project(plan.id, plan.name, plan.client, startDate, plannedEndDate, plan.budget,
                (double) Math.round(plan.weeklyHours * plan.duration));
        return new GeneratedProject(project, plan.scenario, triggerWeek, criticalWeek, plan.bottleneckRole,
                plan.bottleneckWeek, weeks, simulateManualRatings(weeks, plan.budget, registerRandom));
    }

    /** Verzögerung der manuellen Pflege des Risikoregisters in Wochen. */
    static final int REGISTER_DELAY_WEEKS = 2;
    /** Anteil der Wochen, in denen die Einschätzung subjektiv um eine Stufe verschoben ist. */
    static final double REGISTER_SHIFT_SHARE = 0.25;
    /** Anteil der Wochen, in denen das Register nicht gepflegt ist. */
    static final double REGISTER_MISSING_SHARE = 0.15;

    /**
     * Simulierte Einträge im Risikoregister je Woche (FA-17, „bisheriges Vorgehen“ bei H3): Die Einschätzung folgt
     * dem tatsächlichen Zustand mit {@value #REGISTER_DELAY_WEEKS} Wochen Verzug (in den ersten Wochen dem Zustand der
     * ersten Woche): hoch, wenn kritisch (Konzept 5.1); mittel, wenn SPI &lt; 0,9, CPI &lt; 0,9 oder Fehlerrückstau
     * &gt; 1,5; sonst niedrig. In 25 % der Wochen ist sie um eine Stufe verschoben, in 15 % fehlt sie
     * ({@code null} = nicht gepflegt). Eigener Zufallsstrom je Projekt ({@link RandomStream#REGISTER}).
     */
    private static List<ManualRiskRating> simulateManualRatings(List<WeekValues> weeks, double budget,
                                                               RandomSource random) {
        double baseline = CriticalStateRule.defectBaseline(weeks);
        List<ManualRiskRating> ratings = new ArrayList<>();
        for (int i = 0; i < weeks.size(); i++) {
            WeekValues assessed = weeks.get(Math.max(0, i - REGISTER_DELAY_WEEKS));
            int level;
            if (CriticalStateRule.DEFAULT.isCritical(assessed, budget, baseline)) {
                level = 2;
            } else if (CriticalStateRule.spi(assessed) < 0.9 || CriticalStateRule.cpi(assessed, budget) < 0.9
                    || CriticalStateRule.defectBacklog(assessed, baseline) > 1.5) {
                level = 1;
            } else {
                level = 0;
            }
            if (random.chance(REGISTER_SHIFT_SHARE)) {
                level = Math.clamp(level + (random.chance(0.5) ? 1 : -1), 0, 2);
            }
            ratings.add(random.chance(REGISTER_MISSING_SHARE) ? null : ManualRiskRating.values()[level]);
        }
        return ratings;
    }
}
