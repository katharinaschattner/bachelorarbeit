package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.domain.Role;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Zieht die Eckdaten und projektbezogenen Szenarien der synthetischen Projekte (Konzept Abschnitt 7).
 * <p>
 * Umsetzung TA-10 und TA-11: Laufzeit 16–40 Wochen, Budget 50.000–800.000 EUR, 2–4 Rollen aus dem
 * gemeinsamen Pool (Entwicklung immer). Namen und Kunden sind frei erfunden; es gibt keine Personen.
 */
final class ProjectPlanner {

    /** Mischkalkulierter Stundensatz (EUR) zur Umrechnung von Budget in Stunden. */
    static final double HOURLY_RATE = 95.0;

    /** Früheste Projektwoche für t₀, damit die Basiswochen von DEFECT_BACKLOG unbeeinflusst sind. */
    static final int EARLIEST_TRIGGER_PROJECT_WEEK = CriticalStateRule.DEFECT_BASELINE_WEEKS + 1;

    private static final List<Scenario> PROJECT_SCENARIOS = List.of(
            Scenario.SCHEDULE_DRIFT, Scenario.COST_OVERRUN, Scenario.QUALITY_ISSUE, Scenario.SCOPE_CREEP);

    private static final List<Role> OPTIONAL_ROLES = List.of(Role.TEST, Role.ARCHITECTURE, Role.OPERATIONS);

    private static final List<String> TOPICS = List.of(
            "Kundenportal", "ERP-Migration", "Datenplattform", "CRM-Einführung", "Cloud-Migration",
            "Mobile App", "Schnittstellenprojekt", "Reporting-Lösung", "Workflow-Automatisierung",
            "Webshop-Relaunch", "Dokumentenmanagement", "Identity-Management");

    private ProjectPlanner() {
    }

    static List<ProjectPlan> plan(DatasetSpec spec, GeneratorSettings settings) {
        RandomSource random = RandomSource.derived(spec.seed(), RandomStream.PROJECTS, 0);
        List<ProjectPlan> plans = new ArrayList<>();
        Set<Integer> specialistUsers = spec.specialistRole() == null ? Set.of()
                : pickExactly(Math.round(spec.specialistShare() * spec.projectCount()), spec.projectCount(), random);
        Set<Integer> scenarioProjects = spec.exactScenarioCount()
                ? pickExactly(Math.round(settings.projectScenarioShare() * spec.projectCount()), spec.projectCount(),
                RandomSource.derived(spec.seed(), RandomStream.SCENARIOS, 0))
                : null;
        for (int i = 1; i <= spec.projectCount(); i++) {
            String id = String.format("%s%03d", spec.idPrefix(), i);
            int duration = random.uniformInt(16, 40);
            int startWeek = random.uniformInt(spec.startWeekMin(), spec.startWeekMax());
            double budget = Math.round(random.uniform(50_000, 800_000) / 1000) * 1000.0;
            Map<Role, Double> roleMix = drawRoleMix(spec, specialistUsers.contains(i), random);
            ProjectPlan plan = new ProjectPlan(id, random.pick(TOPICS) + " " + id,
                    "Kunde " + (char) ('A' + random.uniformInt(0, 19)), startWeek, duration, budget, roleMix,
                    budget / HOURLY_RATE / duration, random.uniform(0.97, 1.03), random.uniform(0.97, 1.03),
                    10 + budget / 30_000);
            RandomSource scenarioRandom = RandomSource.derived(spec.seed(), RandomStream.SCENARIOS, i);
            boolean hasScenario = scenarioProjects != null ? scenarioProjects.contains(i)
                    : scenarioRandom.chance(settings.projectScenarioShare());
            if (hasScenario) {
                assignScenario(plan, scenarioRandom.pick(PROJECT_SCENARIOS), spec, scenarioRandom);
            }
            plans.add(plan);
        }
        return plans;
    }

    /**
     * Wählt genau {@code count} der Projektnummern 1…n zufällig aus. Im kleinen Portfolio wird so statt einer
     * Wahrscheinlichkeit eine feste Anzahl verwendet (Spezialrolle, projektbezogene Szenarien), damit die
     * Zusammensetzung nicht stark vom Zufall abhängt.
     */
    private static Set<Integer> pickExactly(long count, int n, RandomSource random) {
        Set<Integer> picked = new TreeSet<>();
        List<Integer> candidates = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            candidates.add(i);
        }
        for (int i = 0; i < count; i++) {
            picked.add(candidates.remove(random.uniformInt(0, candidates.size() - 1)));
        }
        return picked;
    }

    /**
     * Entwicklung trägt 50–70 % der Stunden, die übrigen Rollen teilen sich den Rest zufällig. Gibt es eine
     * Spezialrolle, werden die übrigen optionalen Rollen wie üblich gezogen und die Spezialrolle nur bei den
     * ausgewählten Projekten ergänzt.
     */
    private static Map<Role, Double> drawRoleMix(DatasetSpec spec, boolean usesSpecialist, RandomSource random) {
        List<Role> candidates = new ArrayList<>(OPTIONAL_ROLES);
        candidates.remove(spec.specialistRole());
        List<Role> optional = new ArrayList<>();
        int optionalCount = random.uniformInt(1, candidates.size());
        for (int i = 0; i < optionalCount; i++) {
            optional.add(candidates.remove(random.uniformInt(0, candidates.size() - 1)));
        }
        if (usesSpecialist) {
            optional.add(spec.specialistRole());
        }
        double developmentShare = random.uniform(0.5, 0.7);
        Map<Role, Double> weights = new EnumMap<>(Role.class);
        for (Role role : optional) {
            weights.put(role, random.uniform(0.5, 1.5));
        }
        double weightSum = weights.values().stream().mapToDouble(Double::doubleValue).sum();
        Map<Role, Double> mix = new EnumMap<>(Role.class);
        mix.put(Role.DEVELOPMENT, developmentShare);
        weights.forEach((role, weight) -> mix.put(role, (1 - developmentShare) * weight / weightSum));
        return mix;
    }

    /**
     * Setzt Szenario, t₀ und Stärke. t₀ liegt zwischen der 5. Projektwoche und der Projektmitte (und nicht nach
     * {@code latestTriggerWeek}); passt das nicht, bleibt das Projekt unauffällig.
     */
    private static void assignScenario(ProjectPlan plan, Scenario scenario, DatasetSpec spec, RandomSource random) {
        long latestByDataset = (long) spec.latestTriggerWeek() - plan.startWeek + 1;
        int latest = (int) Math.min(plan.duration / 2, latestByDataset);
        if (latest < EARLIEST_TRIGGER_PROJECT_WEEK) {
            return;
        }
        plan.scenario = scenario;
        plan.triggerProjectWeek = random.uniformInt(EARLIEST_TRIGGER_PROJECT_WEEK, latest);
        plan.intensity = switch (scenario) {
            case SCHEDULE_DRIFT -> random.uniform(0.04, 0.08);
            case COST_OVERRUN -> random.uniform(0.06, 0.12);
            case QUALITY_ISSUE -> random.uniform(0.25, 0.40);
            case SCOPE_CREEP -> random.uniform(0.03, 0.05);
            default -> throw new IllegalArgumentException("Kein projektbezogenes Szenario: " + scenario);
        };
    }
}
