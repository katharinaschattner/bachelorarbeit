package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.domain.Role;

import java.util.ArrayList;
import java.util.List;

/**
 * Gemeinsamer Rollenpool: verfügbare Stunden je Rolle und Woche, Kapazitätseinbrüche und Verteilung des
 * Fehlbedarfs auf die Projekte.
 * <p>
 * Umsetzung TA-10 (nur Rollen), TA-11 und Grundlage für FA-14 / ROLE_LOAD (Konzept Abschnitt 7, „Ressourcenengpass“):
 * <ul>
 *     <li>Normalbetrieb: Die Kapazität folgt der Gesamtnachfrage mit einer Auslastung von etwa 82–92 %,
 *     es gibt also keinen Engpass.</li>
 *     <li>Kapazitätseinbruch (Pool-Ereignis): Die Kapazität einer Rolle sinkt für 5–8 Wochen auf 45–65 %.
 *     Betroffen ist eine zufällige Rolle außer Entwicklung bzw. die Spezialrolle des Datensatzes.</li>
 *     <li>Übersteigt die Nachfrage die Kapazität, fehlt insgesamt der Anteil {@code o = (D − C) / D}.
 *     Projekt p mit Nachfrageanteil {@code s_p} erhält davon den Anteil
 *     {@code g_p = o · s_p / Σ s_q²} (höchstens 95 %). Bei gleich großen Projekten fehlt allen der Anteil
 *     {@code o}; große Abnehmer tragen den Engpass überproportional, kleine werden eher bedient. Die Summe
 *     der fehlenden Stunden entspricht (bis auf die Kappung) genau {@code D − C}.</li>
 * </ul>
 */
final class ResourcePool {

    /** Mindestgröße eines Rollenpools in Stunden je Woche. */
    static final double MIN_CAPACITY = 40;

    private static final double MAX_SHORTFALL = 0.95;

    private static final List<Role> BOTTLENECK_ROLES = List.of(Role.TEST, Role.ARCHITECTURE, Role.OPERATIONS);

    /** Kapazitätseinbruch einer Rolle ab {@code startWeek} für {@code duration} Wochen. */
    record BottleneckEvent(Role role, int startWeek, int duration, double capacityFactor) {

        boolean covers(int week) {
            return week >= startWeek && week < startWeek + duration;
        }
    }

    private final int horizon;
    /** Index [Rolle][Woche], Woche 1-basiert. */
    private final double[][] demand;
    private final double[][] capacity;
    private final List<BottleneckEvent> events;

    ResourcePool(int horizon, double[][] demand, double[][] capacity, List<BottleneckEvent> events) {
        this.horizon = horizon;
        this.demand = demand;
        this.capacity = capacity;
        this.events = events;
    }

    /** Baut den Pool aus der Nachfrage aller Projekte auf und zieht die Kapazitätseinbrüche. */
    static ResourcePool build(List<ProjectPlan> plans, DatasetSpec spec) {
        RandomSource random = RandomSource.derived(spec.seed(), RandomStream.POOL, 0);
        int horizon = plans.stream().mapToInt(ProjectPlan::endWeek).max().orElse(0);
        int roles = Role.values().length;
        double[][] demand = new double[roles][horizon + 1];
        for (ProjectPlan plan : plans) {
            for (int week = plan.startWeek; week <= plan.endWeek(); week++) {
                for (Role role : Role.values()) {
                    demand[role.ordinal()][week] += plan.demand[plan.index(week)][role.ordinal()];
                }
            }
        }

        double[][] capacity = new double[roles][horizon + 1];
        for (Role role : Role.values()) {
            double utilisation = random.uniform(0.82, 0.92);
            for (int week = 1; week <= horizon; week++) {
                double target = demand[role.ordinal()][week] / (utilisation * random.gaussian(1, 0.02));
                capacity[role.ordinal()][week] = Math.max(MIN_CAPACITY, Math.round(target));
            }
        }

        List<BottleneckEvent> events = new ArrayList<>();
        int latestStart = Math.min(spec.eventWeekMax(), horizon);
        for (int i = 0; i < spec.bottleneckEvents() && spec.eventWeekMin() <= latestStart; i++) {
            Role role = spec.specialistRole() != null ? spec.specialistRole() : random.pick(BOTTLENECK_ROLES);
            BottleneckEvent event = new BottleneckEvent(role,
                    random.uniformInt(spec.eventWeekMin(), latestStart), random.uniformInt(5, 8),
                    random.uniform(0.45, 0.65));
            events.add(event);
            for (int week = event.startWeek(); week <= horizon && event.covers(week); week++) {
                double[] roleCapacity = capacity[event.role().ordinal()];
                roleCapacity[week] = Math.max(1, Math.round(roleCapacity[week] * event.capacityFactor()));
            }
        }
        return new ResourcePool(horizon, demand, capacity, events);
    }

    /** Verteilt den Fehlbedarf jeder überlasteten Rolle und Woche auf die aktiven Projekte. */
    void allocate(List<ProjectPlan> plans) {
        for (ProjectPlan plan : plans) {
            plan.shortfall = new double[plan.duration][Role.values().length];
        }
        for (int week = 1; week <= horizon; week++) {
            for (Role role : Role.values()) {
                allocate(plans, role, week);
            }
        }
    }

    private void allocate(List<ProjectPlan> plans, Role role, int week) {
        int r = role.ordinal();
        double total = demand[r][week];
        if (total <= capacity[r][week]) {
            return;
        }
        double missingShare = (total - capacity[r][week]) / total;
        double sumOfSquaredShares = 0;
        for (ProjectPlan plan : plans) {
            if (plan.isActive(week)) {
                double share = plan.demand[plan.index(week)][r] / total;
                sumOfSquaredShares += share * share;
            }
        }
        for (ProjectPlan plan : plans) {
            if (!plan.isActive(week) || plan.demand[plan.index(week)][r] <= 0) {
                continue;
            }
            double share = plan.demand[plan.index(week)][r] / total;
            plan.shortfall[plan.index(week)][r] = Math.min(MAX_SHORTFALL, missingShare * share / sumOfSquaredShares);
            if (plan.bottleneckWeek == null) {
                plan.bottleneckWeek = week;
                plan.bottleneckRole = role;
            }
        }
    }

    int horizon() {
        return horizon;
    }

    double capacity(Role role, int week) {
        return capacity[role.ordinal()][week];
    }

    double demand(Role role, int week) {
        return demand[role.ordinal()][week];
    }

    List<BottleneckEvent> events() {
        return List.copyOf(events);
    }
}
