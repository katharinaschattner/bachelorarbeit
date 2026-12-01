package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.GroundTruth;
import at.technikum.wi23b097.fruehwarnsystem.data.generator.Scenario;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectAssignment.Partition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Teilt die historischen Projekte in Trainings- und Testprojekte (Konzept 5.2: 70/30).
 * <p>
 * Umsetzung FA-20 (teilw.) und FA-06: Aufgeteilt wird nach <b>Projekten</b> (nicht nach Wochen), damit keine
 * Wochen desselben Projekts in Training und Test landen. Je Szenario wird getrennt gemischt (geschichtet) und
 * gerundet {@code testShare} der Projekte dem Test zugeordnet. Die Reihenfolge ist fest (Szenarien in
 * Aufzählungsreihenfolge, Projekte nach ID), der Zufall stammt aus einem {@link Random} mit festem Seed.
 */
public final class ProjectSplit {

    private ProjectSplit() {
    }

    /** Zuordnung aller Projekte, sortiert nach Projekt-ID. */
    public static List<ProjectAssignment> assign(Map<String, GroundTruth> groundTruth, double testShare, long seed) {
        Random random = new Random(seed);
        List<ProjectAssignment> assignments = new ArrayList<>();
        for (Scenario scenario : Scenario.values()) {
            List<String> ids = groundTruth.values().stream()
                    .filter(truth -> truth.scenario() == scenario)
                    .map(GroundTruth::projectId).sorted().toList();
            List<String> shuffled = new ArrayList<>(ids);
            Collections.shuffle(shuffled, random);
            long testCount = Math.round(testShare * shuffled.size());
            for (int i = 0; i < shuffled.size(); i++) {
                assignments.add(new ProjectAssignment(shuffled.get(i), scenario.name(),
                        i < testCount ? Partition.TEST : Partition.TRAINING));
            }
        }
        assignments.sort(Comparator.comparing(ProjectAssignment::getProjectId));
        return assignments;
    }
}
