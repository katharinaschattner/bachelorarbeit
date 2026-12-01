package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.GroundTruth;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Baut die Beobachtungen für Training und Test aus Indikatoren und Grundwahrheit (Konzept 5.1).
 * <p>
 * Umsetzung FA-20 (teilw.):
 * <ul>
 *     <li>Eine Beobachtung ist ein Projekt in einer Woche t.</li>
 *     <li>Label = 1, wenn criticalWeek in t+1 … t+Horizont liegt, sonst 0.</li>
 *     <li>Wochen ab criticalWeek werden nicht verwendet: Dann ist das Projekt bereits kritisch, eine Warnung wäre
 *     keine Frühwarnung mehr.</li>
 * </ul>
 */
public final class TrainingDataBuilder {

    private TrainingDataBuilder() {
    }

    /** Beobachtungen in fester Reihenfolge (Projekt-ID, Woche). */
    public static List<Observation> build(Map<String, List<IndicatorSet>> indicatorsByProject,
                                          Map<String, GroundTruth> groundTruth, int horizonWeeks) {
        List<Observation> observations = new ArrayList<>();
        new TreeMap<>(indicatorsByProject).forEach((projectId, sets) -> {
            GroundTruth truth = groundTruth.get(projectId);
            if (truth == null) {
                throw new IllegalArgumentException("Keine Grundwahrheit für Projekt " + projectId);
            }
            Integer criticalWeek = truth.criticalWeek();
            for (IndicatorSet set : sets) {
                if (criticalWeek != null && set.week() >= criticalWeek) {
                    break;
                }
                boolean critical = criticalWeek != null && criticalWeek - set.week() <= horizonWeeks;
                observations.add(new Observation(set, truth.scenario().name(), critical ? 1 : 0));
            }
        });
        return observations;
    }
}
