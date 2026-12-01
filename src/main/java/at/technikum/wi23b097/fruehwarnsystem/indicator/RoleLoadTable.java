package at.technikum.wi23b097.fruehwarnsystem.indicator;

import at.technikum.wi23b097.fruehwarnsystem.domain.QualityIssueType;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacity;
import at.technikum.wi23b097.fruehwarnsystem.domain.SnapshotField;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Auslastung jeder Rolle im gemeinsamen Pool je Woche: Gesamtnachfrage aller Projekte / verfügbare Stunden.
 * <p>
 * Umsetzung FA-02 (Dimension Ressourcen), FA-14 (teilw.), TA-03 und FA-21. Grundlage von ROLE_LOAD und der
 * Anzeige von Engpässen gemeinsam genutzter Rollen (Konzept Abschnitt 4, „Datenqualität der Indikatoren“):
 * <ul>
 *     <li>Fehlt der Bedarf eines Projekts an einer Rolle, wird dessen letzter bekannter Bedarf fortgeschrieben
 *     und die Auslastung als „ersetzt“ markiert.</li>
 *     <li>Liegt für ein Projekt noch gar kein Bedarfswert vor (z. B. Lücke in der ersten Projektwoche), wird es
 *     nicht mitgezählt; die Auslastung ist dann eine Untergrenze und wird als „ersetzt“ markiert.</li>
 *     <li>Ist die Kapazität unbekannt, ist die Auslastung unbekannt; eine ersetzte Kapazität wird vermerkt.</li>
 * </ul>
 */
public final class RoleLoadTable {

    /**
     * Auslastung einer Rolle in einer Woche.
     *
     * @param load     Nachfrage / Kapazität; {@code null}, wenn unbekannt
     * @param demand   Gesamtnachfrage in Stunden; {@code null}, wenn unbekannt
     * @param capacity verfügbare Stunden; {@code null}, wenn unbekannt
     */
    public record RoleLoad(Role role, int week, Double load, Double demand, Double capacity,
                           IndicatorStatus status, List<String> notes) {
    }

    /**
     * Bedarf eines Projekts an einer Rolle in einer Woche, wie er in die Auslastung eingeht.
     *
     * @param hours  Stunden; {@code null}, wenn noch kein Wert vorliegt (dann nicht in der Summe)
     * @param status OK oder REPLACED (beim Import oder hier fortgeschrieben bzw. nicht mitgezählt)
     * @param note   Hinweis bei REPLACED, sonst {@code null}
     */
    public record Demand(Double hours, IndicatorStatus status, String note) {
    }

    private record LoadKey(Role role, int week) {
    }

    private record DemandKey(String projectId, Role role, int week) {
    }

    private final Map<LoadKey, RoleLoad> loads;
    private final Map<DemandKey, Demand> demands;

    private RoleLoadTable(Map<LoadKey, RoleLoad> loads, Map<DemandKey, Demand> demands) {
        this.loads = loads;
        this.demands = demands;
    }

    public static RoleLoadTable build(Collection<WeeklySnapshot> snapshots, Collection<RoleCapacity> capacities) {
        Map<DemandKey, Demand> demands = effectiveDemands(snapshots);

        Map<Integer, List<DemandKey>> keysByWeek = new TreeMap<>();
        demands.keySet().stream()
                .sorted(Comparator.comparing(DemandKey::projectId).thenComparing(DemandKey::role))
                .forEach(key -> keysByWeek.computeIfAbsent(key.week(), w -> new ArrayList<>()).add(key));
        Map<LoadKey, RoleCapacity> capacityByKey = new HashMap<>();
        capacities.forEach(capacity -> capacityByKey.put(new LoadKey(capacity.getRole(), capacity.getWeek()), capacity));

        Map<LoadKey, RoleLoad> loads = new HashMap<>();
        keysByWeek.forEach((week, keys) -> {
            for (Role role : Role.values()) {
                Map<String, Demand> roleDemands = new TreeMap<>();
                keys.stream().filter(key -> key.role() == role)
                        .forEach(key -> roleDemands.put(key.projectId(), demands.get(key)));
                loads.put(new LoadKey(role, week),
                        calculate(role, week, roleDemands, capacityByKey.get(new LoadKey(role, week))));
            }
        });
        return new RoleLoadTable(loads, demands);
    }

    /** Bedarf je Projekt, Rolle und Woche; fehlende Werte werden je Projekt mit dem letzten bekannten fortgeschrieben. */
    private static Map<DemandKey, Demand> effectiveDemands(Collection<WeeklySnapshot> snapshots) {
        Map<DemandKey, Demand> demands = new HashMap<>();
        Map<String, Map<Role, WeeklySnapshot>> lastKnown = new HashMap<>();
        List<WeeklySnapshot> sorted = snapshots.stream()
                .sorted(Comparator.comparing(WeeklySnapshot::getProjectId).thenComparing(WeeklySnapshot::getWeek))
                .toList();
        for (WeeklySnapshot snapshot : sorted) {
            Map<Role, WeeklySnapshot> known = lastKnown.computeIfAbsent(snapshot.getProjectId(),
                    id -> new EnumMap<>(Role.class));
            for (Role role : Role.values()) {
                SnapshotField field = SnapshotField.demandOf(role);
                Double hours = snapshot.getValue(field);
                String where = "Bedarf " + role.getLabel() + " von Projekt " + snapshot.getProjectId()
                        + " in Woche " + snapshot.getWeek();
                Demand demand;
                if (hours != null) {
                    known.put(role, snapshot);
                    demand = snapshot.hasFlag(field, QualityIssueType.REPLACED)
                            ? new Demand(hours, IndicatorStatus.REPLACED, where + " ersetzt")
                            : new Demand(hours, IndicatorStatus.OK, null);
                } else if (known.containsKey(role)) {
                    WeeklySnapshot source = known.get(role);
                    demand = new Demand(source.getValue(field), IndicatorStatus.REPLACED,
                            where + " unbekannt – Wert aus Woche " + source.getWeek() + " fortgeschrieben");
                } else {
                    demand = new Demand(null, IndicatorStatus.REPLACED, where + " unbekannt (noch kein Wert "
                            + "vorhanden) – nicht mitgezählt, Auslastung ist eine Untergrenze");
                }
                demands.put(new DemandKey(snapshot.getProjectId(), role, snapshot.getWeek()), demand);
            }
        }
        return demands;
    }

    /**
     * Auslastung einer Rolle in einer Woche. Hinweise zu ersetzten bzw. nicht mitgezählten Bedarfen werden je Rolle
     * zu einem Satz mit den betroffenen Projekten zusammengefasst, damit Erklärungen lesbar bleiben (FA-21).
     *
     * @param roleDemands Bedarf je Projekt-ID (sortiert)
     */
    private static RoleLoad calculate(Role role, int week, Map<String, Demand> roleDemands, RoleCapacity capacity) {
        InputTracker tracker = new InputTracker();
        double demand = 0;
        List<String> replaced = new ArrayList<>();
        List<String> withoutValue = new ArrayList<>();
        for (Map.Entry<String, Demand> entry : roleDemands.entrySet()) {
            Demand projectDemand = entry.getValue();
            if (projectDemand.hours() != null) {
                demand += projectDemand.hours();
                if (projectDemand.status() == IndicatorStatus.REPLACED) {
                    replaced.add(entry.getKey());
                }
            } else {
                withoutValue.add(entry.getKey());
            }
        }
        String where = "Bedarf " + role.getLabel() + " in Woche " + week;
        if (!replaced.isEmpty()) {
            tracker.markReplaced(where + " ersetzt (letzter bekannter Wert fortgeschrieben) bei "
                    + projects(replaced));
        }
        if (!withoutValue.isEmpty()) {
            tracker.markReplaced(where + " noch ohne Wert bei " + projects(withoutValue)
                    + " – nicht mitgezählt, Auslastung ist eine Untergrenze");
        }

        Double hours = capacity == null ? null : capacity.getAvailableHours();
        String capacityWhere = "Kapazität " + role.getLabel() + " in Woche " + week;
        if (hours == null) {
            tracker.markUnknown(capacityWhere + " unbekannt");
        } else if (capacity.getQualityIssue() == QualityIssueType.REPLACED) {
            tracker.markReplaced(capacityWhere + " ersetzt");
        }

        IndicatorValue value = tracker.result(IndicatorCode.ROLE_LOAD, tracker.isUnknown() ? null : demand / hours);
        return new RoleLoad(role, week, value.value(), tracker.isUnknown() ? null : demand, hours, value.status(),
                value.notes());
    }

    private static String projects(List<String> projectIds) {
        return projectIds.size() + (projectIds.size() == 1 ? " Projekt: " : " Projekten: ") + String.join(", ", projectIds);
    }

    /** Auslastung einer Rolle in einer Woche; ohne Daten (keine Kapazität, keine Projekte) unbekannt. */
    public RoleLoad get(Role role, int week) {
        RoleLoad load = loads.get(new LoadKey(role, week));
        if (load == null) {
            return new RoleLoad(role, week, null, null, null, IndicatorStatus.UNKNOWN,
                    List.of("Keine Daten zu " + role.getLabel() + " in Woche " + week));
        }
        return load;
    }

    /** Bedarf eines Projekts an einer Rolle in einer Woche (mit Fortschreibung); unbekannt, wenn nicht enthalten. */
    public Demand demand(String projectId, Role role, int week) {
        Demand demand = demands.get(new DemandKey(projectId, role, week));
        if (demand == null) {
            return new Demand(null, IndicatorStatus.UNKNOWN,
                    "Keine Daten zum Bedarf " + role.getLabel() + " von Projekt " + projectId + " in Woche " + week);
        }
        return demand;
    }
}
