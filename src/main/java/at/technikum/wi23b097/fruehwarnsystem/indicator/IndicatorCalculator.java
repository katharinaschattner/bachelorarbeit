package at.technikum.wi23b097.fruehwarnsystem.indicator;

import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacity;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;
import at.technikum.wi23b097.fruehwarnsystem.indicator.RoleLoadTable.RoleLoad;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

public final class IndicatorCalculator {

    static final int SPI_TREND_WEEKS = 4;
    static final int DEFECT_BASELINE_WEEKS = 4;
    static final int DEFECT_NET_WEEKS = 3;
    static final int SCOPE_CHANGE_WEEKS = 4;

    private IndicatorCalculator() {
    }

    /**
     * Indikatoren aller Projekte eines Datenstands (nach Projekt-ID sortiert) für alle Wochen. Die
     * Rollenauslastung wird aus den Wochenständen aller Projekte und den Kapazitäten bestimmt.
     */
    public static Map<String, List<IndicatorSet>> calculateDataset(Collection<Project> projects,
                                                                  Collection<WeeklySnapshot> snapshots,
                                                                  Collection<RoleCapacity> capacities) {
        RoleLoadTable roleLoads = RoleLoadTable.build(snapshots, capacities);
        Map<String, List<WeeklySnapshot>> byProject = snapshots.stream()
                .sorted(Comparator.comparing(WeeklySnapshot::getWeek))
                .collect(Collectors.groupingBy(WeeklySnapshot::getProjectId, TreeMap::new, Collectors.toList()));
        Map<String, List<IndicatorSet>> result = new TreeMap<>();
        for (Project project : projects) {
            List<WeeklySnapshot> history = byProject.getOrDefault(project.getId(), List.of());
            if (!history.isEmpty()) {
                result.put(project.getId(), calculateAll(project, history, roleLoads));
            }
        }
        return result;
    }

    /** Indikatoren für jede Woche des Verlaufs (Wochenstände aufsteigend sortiert und lückenlos). */
    public static List<IndicatorSet> calculateAll(Project project, List<WeeklySnapshot> history,
                                                  RoleLoadTable roleLoads) {
        List<IndicatorSet> result = new ArrayList<>(history.size());
        for (int i = 0; i < history.size(); i++) {
            result.add(calculate(project, history.subList(0, i + 1), roleLoads));
        }
        return result;
    }

    /** Indikatoren für die letzte Woche des übergebenen Verlaufs. */
    public static IndicatorSet calculate(Project project, List<WeeklySnapshot> history, RoleLoadTable roleLoads) {
        WeeklySnapshot current = history.getLast();
        Map<IndicatorCode, IndicatorValue> values = new EnumMap<>(IndicatorCode.class);
        values.put(IndicatorCode.SPI, spi(current));
        values.put(IndicatorCode.SPI_TREND, spiTrend(history));
        values.put(IndicatorCode.CPI, cpi(current, project.getBudget()));
        values.put(IndicatorCode.BURN, burn(current, project.getBudget()));
        values.put(IndicatorCode.DEFECT_BACKLOG, defectBacklog(history));
        values.put(IndicatorCode.DEFECT_NET, defectNet(history));
        values.put(IndicatorCode.SCOPE_CHANGE, scopeChange(history));
        values.put(IndicatorCode.ROLE_LOAD, roleLoad(current, roleLoads));
        return new IndicatorSet(current.getProjectId(), current.getWeek(), values);
    }

    /** SPI = actualProgress / plannedProgress. */
    static IndicatorValue spi(WeeklySnapshot snapshot) {
        InputTracker tracker = new InputTracker();
        return tracker.result(IndicatorCode.SPI, spiValue(snapshot, tracker));
    }

    /** SPI_TREND = Steigung des SPI über die letzten 4 Wochen (lineare Regression, Einheit: SPI je Woche). */
    static IndicatorValue spiTrend(List<WeeklySnapshot> history) {
        InputTracker tracker = new InputTracker();
        List<WeeklySnapshot> window = lastWeeks(history, SPI_TREND_WEEKS, tracker);
        double[] weeks = new double[window.size()];
        double[] spis = new double[window.size()];
        for (int i = 0; i < window.size(); i++) {
            weeks[i] = window.get(i).getWeek();
            Double spi = spiValue(window.get(i), tracker);
            spis[i] = spi == null ? Double.NaN : spi;
        }
        if (window.size() < 2) {
            tracker.markInsufficientHistory("Terminentwicklung braucht mindestens 2 Wochen Verlauf");
        }
        return tracker.result(IndicatorCode.SPI_TREND, tracker.hasNoValue() ? null : slope(weeks, spis));
    }

    /** CPI = (actualProgress × budget) / actualCost. */
    static IndicatorValue cpi(WeeklySnapshot snapshot, double budget) {
        InputTracker tracker = new InputTracker();
        Double progress = tracker.value(snapshot, SnapshotField.ACTUAL_PROGRESS);
        Double cost = tracker.value(snapshot, SnapshotField.ACTUAL_COST);
        if (cost != null && cost == 0) {
            tracker.markUnknown("Kostenleistung nicht definiert: bisherige Kosten in Woche " + snapshot.getWeek() + " sind 0");
        }
        return tracker.result(IndicatorCode.CPI, tracker.isUnknown() ? null : progress * budget / cost);
    }

    /** BURN = (actualCost / budget) − actualProgress. */
    static IndicatorValue burn(WeeklySnapshot snapshot, double budget) {
        InputTracker tracker = new InputTracker();
        Double cost = tracker.value(snapshot, SnapshotField.ACTUAL_COST);
        Double progress = tracker.value(snapshot, SnapshotField.ACTUAL_PROGRESS);
        return tracker.result(IndicatorCode.BURN, tracker.isUnknown() ? null : cost / budget - progress);
    }

    /**
     * DEFECT_BACKLOG = openDefects / max(1, Mittelwert openDefects der ersten 4 Projektwochen).
     */
    static IndicatorValue defectBacklog(List<WeeklySnapshot> history) {
        InputTracker tracker = new InputTracker();
        Double open = tracker.value(history.getLast(), SnapshotField.OPEN_DEFECTS);

        List<WeeklySnapshot> baselineWeeks = history.subList(0, Math.min(DEFECT_BASELINE_WEEKS, history.size()));
        if (baselineWeeks.size() < DEFECT_BASELINE_WEEKS) {
            tracker.note("Basis bisher aus " + baselineWeeks.size() + " statt " + DEFECT_BASELINE_WEEKS + " Wochen");
        }
        double sum = 0;
        int known = 0;
        for (WeeklySnapshot snapshot : baselineWeeks) {
            Double value = snapshot.getValue(SnapshotField.OPEN_DEFECTS);
            if (value == null) {
                tracker.markReplaced("Basis ohne Woche " + snapshot.getWeek() + " berechnet (offene Fehler unbekannt)");
                continue;
            }
            if (snapshot.hasFlag(SnapshotField.OPEN_DEFECTS, QualityIssueType.REPLACED)) {
                tracker.markReplaced("Basis: offene Fehler in Woche " + snapshot.getWeek() + " ersetzt");
            }
            sum += value;
            known++;
        }
        if (known == 0) {
            tracker.markUnknown("Basis für Fehlerrückstau unbekannt: keine offenen Fehler der ersten Wochen bekannt");
        }
        return tracker.result(IndicatorCode.DEFECT_BACKLOG,
                tracker.isUnknown() ? null : open / Math.max(1, sum / known));
    }

    /** DEFECT_NET = Mittelwert (newDefects − closedDefects) der letzten 3 Wochen. */
    static IndicatorValue defectNet(List<WeeklySnapshot> history) {
        InputTracker tracker = new InputTracker();
        List<WeeklySnapshot> window = lastWeeks(history, DEFECT_NET_WEEKS, tracker);
        double sum = 0;
        for (WeeklySnapshot snapshot : window) {
            Double opened = tracker.value(snapshot, SnapshotField.NEW_DEFECTS);
            Double closed = tracker.value(snapshot, SnapshotField.CLOSED_DEFECTS);
            if (opened != null && closed != null) {
                sum += opened - closed;
            }
        }
        return tracker.result(IndicatorCode.DEFECT_NET, tracker.isUnknown() ? null : sum / window.size());
    }

    /** SCOPE_CHANGE = Summe changeRequests der letzten 4 Wochen. */
    static IndicatorValue scopeChange(List<WeeklySnapshot> history) {
        InputTracker tracker = new InputTracker();
        double sum = 0;
        for (WeeklySnapshot snapshot : lastWeeks(history, SCOPE_CHANGE_WEEKS, tracker)) {
            Double changes = tracker.value(snapshot, SnapshotField.CHANGE_REQUESTS);
            if (changes != null) {
                sum += changes;
            }
        }
        return tracker.result(IndicatorCode.SCOPE_CHANGE, tracker.isUnknown() ? null : sum);
    }

    /**
     * ROLE_LOAD = höchste Auslastung (Gesamtnachfrage aller Projekte / verfügbare Stunden) über die Rollen, die
     * das Projekt in dieser Woche benötigt. Der eigene Bedarf wird wie der aller Projekte bei Lücken mit dem
     * letzten bekannten Wert fortgeschrieben ({@link RoleLoadTable}); gibt es noch keinen Wert, zählt die Rolle
     * als benötigt. Ein Projekt ohne Rollenbedarf hat die Auslastung 0.
     */
    static IndicatorValue roleLoad(WeeklySnapshot snapshot, RoleLoadTable roleLoads) {
        InputTracker tracker = new InputTracker();
        RoleLoad highest = null;
        for (Role role : Role.values()) {
            RoleLoadTable.Demand ownDemand = roleLoads.demand(snapshot.getProjectId(), role, snapshot.getWeek());
            if (ownDemand.hours() != null && ownDemand.hours() == 0) {
                continue;
            }
            RoleLoad load = roleLoads.get(role, snapshot.getWeek());
            tracker.include(load.status(), load.notes());
            if (load.load() != null && (highest == null || load.load() > highest.load())) {
                highest = load;
            }
        }
        if (highest == null) {
            if (tracker.isUnknown()) {
                return tracker.result(IndicatorCode.ROLE_LOAD, null);
            }
            tracker.note("Projekt benötigt in Woche " + snapshot.getWeek() + " keine Rolle aus dem Pool");
            return tracker.result(IndicatorCode.ROLE_LOAD, 0.0);
        }
        String detail = String.format("am stärksten ausgelastet: %s (%.0f %%)", highest.role().getLabel(),
                100 * highest.load());
        return tracker.result(IndicatorCode.ROLE_LOAD, highest.load(), detail);
    }

    private static Double spiValue(WeeklySnapshot snapshot, InputTracker tracker) {
        Double planned = tracker.value(snapshot, SnapshotField.PLANNED_PROGRESS);
        Double actual = tracker.value(snapshot, SnapshotField.ACTUAL_PROGRESS);
        if (planned == null || actual == null) {
            return null;
        }
        if (planned == 0) {
            tracker.markUnknown("Terminleistung nicht definiert: geplanter Fertigstellungsgrad in Woche "
                    + snapshot.getWeek() + " ist 0");
            return null;
        }
        return actual / planned;
    }

    /** Die letzten {@code weeks} Wochenstände; ein verkürztes Fenster wird vermerkt. */
    private static List<WeeklySnapshot> lastWeeks(List<WeeklySnapshot> history, int weeks, InputTracker tracker) {
        if (history.size() < weeks) {
            tracker.note("Zeitfenster verkürzt: " + history.size() + " statt " + weeks + " Wochen");
        }
        return history.subList(Math.max(0, history.size() - weeks), history.size());
    }

    /** Steigung der Regressionsgeraden durch die Punkte (x, y) (Kleinste-Quadrate-Methode). */
    static double slope(double[] x, double[] y) {
        double meanX = 0;
        double meanY = 0;
        for (int i = 0; i < x.length; i++) {
            meanX += x[i] / x.length;
            meanY += y[i] / y.length;
        }
        double numerator = 0;
        double denominator = 0;
        for (int i = 0; i < x.length; i++) {
            numerator += (x[i] - meanX) * (y[i] - meanY);
            denominator += (x[i] - meanX) * (x[i] - meanX);
        }
        return numerator / denominator;
    }
}
