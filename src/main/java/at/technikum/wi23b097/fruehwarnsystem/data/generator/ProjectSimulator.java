package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.domain.Role;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Simuliert den wöchentlichen Verlauf eines Projekts gemäß seinem Szenario (Konzept Abschnitt 7).
 * <p>
 * Umsetzung TA-11. Modell je Projektwoche k (Dauer D, t₀ = Eintrittswoche des Szenarios):
 * <ul>
 *     <li>Plan: geplanter Fertigstellungsgrad k / D (linear).</li>
 *     <li>Fortschritt: (1 / D) · Produktivität · Rauschen · Szenariofaktor · Engpassfaktor.
 *     Der Engpassfaktor ist Π (1 − 0,9 · Fehlanteil der Rolle): Fehlt eine benötigte Rolle, stockt auch die
 *     übrige Arbeit (Abhängigkeit).</li>
 *     <li>Kosten: tatsächlich geleistete Stunden · Stundensatz · Kostenfaktor · Rauschen · Szenariofaktor.</li>
 *     <li>Fehler: Zugang Poisson-verteilt (einzige Zufallsquelle); Behebungen folgen dem Bestand und ziehen
 *     ihn zum Grundniveau zurück. Der Startbestand liegt im Gleichgewicht.</li>
 * </ul>
 * Szenarien: SCHEDULE_DRIFT (Fortschritt sinkt ab t₀ zunehmend), COST_OVERRUN (Kosten je Stunde steigen
 * ab t₀), QUALITY_ISSUE (Fehlerzugang steigt ab t₀, ab t₀ + 4 Nacharbeit mit 75 % Fortschritt),
 * SCOPE_CREEP (gehäufte Änderungsanforderungen ab t₀, ab t₀ + 3 weniger Fortschritt und höhere Kosten),
 * RESOURCE_BOTTLENECK (nur über den Engpassfaktor).
 */
final class ProjectSimulator {

    /** Wie stark eine fehlende Rolle den Gesamtfortschritt bremst. */
    static final double DEPENDENCY = 0.9;

    private static final double DEFECT_INFLOW_SHARE = 0.3;
    private static final double DEFECT_REVERSION = 0.35;
    private static final double CHANGE_REQUEST_RATE = 0.3;
    private static final double SCOPE_CREEP_CHANGE_REQUEST_RATE = 2.5;

    private ProjectSimulator() {
    }

    static List<WeekValues> simulate(ProjectPlan plan, RandomSource random) {
        List<WeekValues> weeks = new ArrayList<>(plan.duration);
        double progress = 0;
        double cost = 0;
        double defectRate = DEFECT_INFLOW_SHARE * plan.defectLevel;
        int openDefects = (int) Math.round((1 - DEFECT_INFLOW_SHARE) * plan.defectLevel);

        for (int k = 1; k <= plan.duration; k++) {
            double[] demand = plan.demand[k - 1];
            double[] shortfall = plan.shortfall[k - 1];
            double blocked = 1;
            double receivedHours = 0;
            Map<Role, Double> roleDemand = new EnumMap<>(Role.class);
            for (Role role : Role.values()) {
                int r = role.ordinal();
                blocked *= 1 - DEPENDENCY * shortfall[r];
                receivedHours += demand[r] * (1 - shortfall[r]);
                roleDemand.put(role, demand[r]);
            }

            double velocity = plan.efficiency * Math.max(0, random.gaussian(1, 0.08)) * speedFactor(plan, k)
                    * blocked / plan.duration;
            progress = Math.min(1, progress + velocity);
            cost += receivedHours * ProjectPlanner.HOURLY_RATE * plan.costEfficiency
                    * Math.max(0, random.gaussian(1, 0.04)) * costFactor(plan, k);

            int newDefects = random.poisson(defectRate * defectInflowFactor(plan, k));
            double closingRate = isActive(plan, Scenario.QUALITY_ISSUE, k)
                    ? defectRate * 1.1
                    : defectRate + DEFECT_REVERSION * (openDefects + newDefects - plan.defectLevel);
            int closedDefects = (int) Math.clamp(Math.round(closingRate), 0, openDefects + newDefects);
            openDefects += newDefects - closedDefects;

            int changeRequests = random.poisson(isActive(plan, Scenario.SCOPE_CREEP, k)
                    ? SCOPE_CREEP_CHANGE_REQUEST_RATE : CHANGE_REQUEST_RATE);

            weeks.add(new WeekValues(plan.startWeek + k - 1, round4((double) k / plan.duration), round4(progress),
                    Math.round(cost), openDefects, newDefects, closedDefects, changeRequests, roleDemand));
        }
        return weeks;
    }

    /** {@code true}, wenn das Projekt dieses Szenario hat und Woche k nach t₀ liegt. */
    private static boolean isActive(ProjectPlan plan, Scenario scenario, int k) {
        return plan.scenario == scenario && plan.triggerProjectWeek != null && k >= plan.triggerProjectWeek;
    }

    /** Wochen seit t₀ (t₀ selbst = 1). */
    private static int weeksSinceTrigger(ProjectPlan plan, int k) {
        return k - plan.triggerProjectWeek + 1;
    }

    private static double speedFactor(ProjectPlan plan, int k) {
        if (isActive(plan, Scenario.SCHEDULE_DRIFT, k)) {
            return Math.max(0.3, 1 - plan.intensity * weeksSinceTrigger(plan, k));
        }
        if (isActive(plan, Scenario.QUALITY_ISSUE, k) && weeksSinceTrigger(plan, k) > 4) {
            return 0.75;
        }
        if (isActive(plan, Scenario.SCOPE_CREEP, k) && weeksSinceTrigger(plan, k) > 3) {
            return Math.max(0.5, 1 - plan.intensity * (weeksSinceTrigger(plan, k) - 3));
        }
        return 1;
    }

    private static double costFactor(ProjectPlan plan, int k) {
        if (isActive(plan, Scenario.COST_OVERRUN, k)) {
            return Math.min(2.5, 1 + plan.intensity * weeksSinceTrigger(plan, k));
        }
        if (isActive(plan, Scenario.SCOPE_CREEP, k) && weeksSinceTrigger(plan, k) > 3) {
            return Math.min(1.8, 1 + plan.intensity * (weeksSinceTrigger(plan, k) - 3));
        }
        return 1;
    }

    private static double defectInflowFactor(ProjectPlan plan, int k) {
        if (isActive(plan, Scenario.QUALITY_ISSUE, k)) {
            return Math.min(4, 1 + plan.intensity * weeksSinceTrigger(plan, k));
        }
        return 1;
    }

    static double round4(double value) {
        return Math.round(value * 10_000) / 10_000.0;
    }
}
