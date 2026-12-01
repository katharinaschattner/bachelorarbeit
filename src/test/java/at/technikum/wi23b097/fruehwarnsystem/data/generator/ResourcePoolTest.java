package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Tests der Verteilung des Fehlbedarfs bei einem Engpass (Konzept Abschnitt 7, FA-14). */
class ResourcePoolTest {

    private static ProjectPlan planWithTestDemand(String id, double hours) {
        ProjectPlan plan = new ProjectPlan(id, id, "Kunde A", 1, 1, 100_000, Map.of(Role.TEST, 1.0), hours, 1, 1, 10);
        plan.demand = new double[1][Role.values().length];
        plan.demand[0][Role.TEST.ordinal()] = hours;
        return plan;
    }

    private static ResourcePool poolWithTestCapacity(double demand, double capacity) {
        double[][] demands = new double[Role.values().length][2];
        double[][] capacities = new double[Role.values().length][2];
        for (Role role : Role.values()) {
            capacities[role.ordinal()][1] = 1000;
        }
        demands[Role.TEST.ordinal()][1] = demand;
        capacities[Role.TEST.ordinal()][1] = capacity;
        return new ResourcePool(1, demands, capacities, List.of());
    }

    @Test
    void largerShareOfRoleDemandMeansStrongerShortfall() {
        ProjectPlan small1 = planWithTestDemand("A", 10);
        ProjectPlan small2 = planWithTestDemand("B", 10);
        ProjectPlan large = planWithTestDemand("C", 80);
        List<ProjectPlan> plans = List.of(small1, small2, large);

        poolWithTestCapacity(100, 50).allocate(plans);

        double smallShortfall = small1.shortfall[0][Role.TEST.ordinal()];
        double largeShortfall = large.shortfall[0][Role.TEST.ordinal()];
        assertThat(largeShortfall).isGreaterThan(5 * smallShortfall);
        // Die fehlenden Stunden ergeben zusammen genau die Lücke von 50 Stunden
        double missingHours = plans.stream()
                .mapToDouble(plan -> plan.demand[0][Role.TEST.ordinal()] * plan.shortfall[0][Role.TEST.ordinal()])
                .sum();
        assertThat(missingHours).isCloseTo(50, within(1e-9));
        assertThat(large.bottleneckRole).isEqualTo(Role.TEST);
        assertThat(large.bottleneckWeek).isEqualTo(1);
    }

    @Test
    void equalSharesAreAffectedEqually() {
        ProjectPlan a = planWithTestDemand("A", 30);
        ProjectPlan b = planWithTestDemand("B", 30);

        poolWithTestCapacity(60, 45).allocate(List.of(a, b));

        assertThat(a.shortfall[0][Role.TEST.ordinal()]).isCloseTo(0.25, within(1e-9));
        assertThat(b.shortfall[0][Role.TEST.ordinal()]).isCloseTo(0.25, within(1e-9));
    }

    @Test
    void noShortfallWithoutOverload() {
        ProjectPlan a = planWithTestDemand("A", 30);

        poolWithTestCapacity(30, 40).allocate(List.of(a));

        assertThat(a.shortfall[0][Role.TEST.ordinal()]).isZero();
        assertThat(a.bottleneckWeek).isNull();
    }
}
