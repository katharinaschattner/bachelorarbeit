package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.domain.Role;

import java.util.EnumMap;
import java.util.Map;

/**
 * Geplante Eckdaten und Szenario eines synthetischen Projekts sowie die ihm im Rollenpool fehlenden Stunden.
 * <p>
 * Umsetzung TA-11. Wochenangaben mit „ProjectWeek“ zählen ab Projektstart (1, 2, …), alle anderen sind
 * globale Wochen des Datensatzes.
 */
final class ProjectPlan {

    final String id;
    final String name;
    final String client;
    final int startWeek;
    final int duration;
    final double budget;
    /** Anteil der Rollen an den Wochenstunden des Projekts (Summe 1). */
    final Map<Role, Double> roleMix;
    /** Geplante Stunden je Woche über alle Rollen. */
    final double weeklyHours;
    /** Produktivität (Fortschritt je Stunde relativ zum Plan). */
    final double efficiency;
    /** Kostenfaktor (Kosten je Stunde relativ zum Plan). */
    final double costEfficiency;
    /** Grundniveau offener Fehler. */
    final double defectLevel;

    Scenario scenario = Scenario.NORMAL;
    /** t₀ eines projektbezogenen Szenarios in Projektwochen, sonst {@code null}. */
    Integer triggerProjectWeek;
    /** Stärke des Szenarios (Steigung je Woche). */
    double intensity;

    /** Benötigte Stunden je Projektwoche (Index 0 = Woche 1) und Rolle. */
    double[][] demand;
    /** Anteil der benötigten Stunden, die der Rollenpool nicht liefern kann, je Projektwoche und Rolle. */
    double[][] shortfall;
    /** Rolle und erste globale Woche, in der das Projekt von einem Kapazitätseinbruch betroffen ist. */
    Role bottleneckRole;
    Integer bottleneckWeek;

    ProjectPlan(String id, String name, String client, int startWeek, int duration, double budget,
                Map<Role, Double> roleMix, double weeklyHours, double efficiency, double costEfficiency,
                double defectLevel) {
        this.id = id;
        this.name = name;
        this.client = client;
        this.startWeek = startWeek;
        this.duration = duration;
        this.budget = budget;
        this.roleMix = new EnumMap<>(roleMix);
        this.weeklyHours = weeklyHours;
        this.efficiency = efficiency;
        this.costEfficiency = costEfficiency;
        this.defectLevel = defectLevel;
    }

    int endWeek() {
        return startWeek + duration - 1;
    }

    boolean isActive(int week) {
        return week >= startWeek && week <= endWeek();
    }

    /** Globale Woche → Index der Projektwoche (0-basiert). */
    int index(int week) {
        return week - startWeek;
    }

    /** Globale Woche von t₀ eines projektbezogenen Szenarios oder {@code null}. */
    Integer triggerWeek() {
        return triggerProjectWeek == null ? null : startWeek + triggerProjectWeek - 1;
    }
}
