package at.technikum.wi23b097.fruehwarnsystem.alert;

import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * Bestimmt aus dem Stufenverlauf eines Projekts, wann ein Alert entsteht (Konzept Abschnitt 6).
 * <p>
 * Umsetzung FA-04: Ein Alert entsteht beim Wechsel in eine höhere Stufe (Grün→Gelb, Gelb→Rot, Grün→Rot). Ist
 * bereits die erste Bewertung eines Projekts Gelb oder Rot, gilt das als Wechsel von „keine Bewertung“.
 */
public final class AlertGenerator {

    /** Stufe eines Projekts in einer Woche. */
    public record WeekLevel(int week, WarningLevel level) {
    }

    /** Wechsel in eine höhere Stufe; {@code previous} ist {@code null} bei der ersten Bewertung. */
    public record LevelIncrease(int week, WarningLevel level, WarningLevel previous) {
    }

    private AlertGenerator() {
    }

    /** @param levels Stufen eines Projekts in Wochenreihenfolge */
    public static List<LevelIncrease> increases(List<WeekLevel> levels) {
        List<LevelIncrease> increases = new ArrayList<>();
        WarningLevel previous = null;
        for (WeekLevel current : levels) {
            if (current.level() != WarningLevel.GREEN && current.level().isHigherThan(previous)) {
                increases.add(new LevelIncrease(current.week(), current.level(), previous));
            }
            previous = current.level();
        }
        return increases;
    }
}
