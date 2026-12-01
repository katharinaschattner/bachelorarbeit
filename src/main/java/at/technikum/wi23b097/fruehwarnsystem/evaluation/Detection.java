package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import at.technikum.wi23b097.fruehwarnsystem.data.generator.Scenario;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ManualRiskRating;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ReferenceLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.evaluation.SeedContext.ProjectHistory;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;
import at.technikum.wi23b097.fruehwarnsystem.reference.ReferenceProcedure;
import at.technikum.wi23b097.fruehwarnsystem.scoring.RiskScorer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Zeit bis zur Risikoerkennung je Verfahren (H3) und Grundlage der Sensitivitätsanalyse (H4).
 * <p>
 * Umsetzung TA-11 (Konzept Abschnitt 10). Die Warnungen werden für jede untersuchte Konfiguration <b>aus den
 * Bewertungen selbst</b> berechnet, nicht aus gespeicherten Alerts. Die erste Woche, in der ein Verfahren mindestens
 * die betrachtete Stufe meldet, ist genau die Woche des ersten Alerts dieser Stufe (Wechsel in diese oder eine höhere
 * Stufe).
 * <ul>
 *     <li>Problemfall: criticalWeek gesetzt. Erkannt, wenn die erste Warnung strikt vor criticalWeek liegt;
 *     Vorlaufzeit = criticalWeek − Woche der ersten Warnung.</li>
 *     <li>Variante „ab Problembeginn“: Es zählen nur Warnungen ab triggerWeek (Beginn des Szenarios), damit
 *     zufällige frühere Warnungen nicht als Erkennung gelten.</li>
 *     <li>Falschalarm: NORMAL-Projekt ohne criticalWeek mit mindestens einer Warnung (alle Wochen).</li>
 *     <li>„Betroffen, nicht kritisch“ (Problemszenario ohne criticalWeek): getrennt ausgewiesen, weder Treffer noch
 *     Falschalarm.</li>
 *     <li>Risikoregister: Warnung bei „hoch“ (Variante: „mittel“ oder „hoch“); „nicht gepflegt“ ist keine Warnung.</li>
 *     <li>Ampelverfahren: „nicht bewertbar“ ist keine Warnung.</li>
 * </ul>
 */
public final class Detection {

    /** Verfahren und Variante. */
    public enum Method {
        SYSTEM_RED("System", "Rot"),
        SYSTEM_YELLOW_OR_RED("System", "Gelb oder Rot"),
        REFERENCE_RED("Ampel", "Rot"),
        REFERENCE_YELLOW_OR_RED("Ampel", "Gelb oder Rot"),
        REGISTER_HIGH("Risikoregister", "hoch"),
        REGISTER_MEDIUM_OR_HIGH("Risikoregister", "mittel oder hoch");

        private final String procedure;
        private final String variant;

        Method(String procedure, String variant) {
            this.procedure = procedure;
            this.variant = variant;
        }

        public String procedure() {
            return procedure;
        }

        public String variant() {
            return variant;
        }

        public String label() {
            return procedure + " (" + variant + ")";
        }
    }

    /** Wochenweise Warnungen eines Projekts für ein Verfahren. */
    public record Timeline(String projectId, Scenario scenario, Integer triggerWeek, Integer criticalWeek,
                           List<Integer> weeks, List<Boolean> warnings) {

        /** Erste Woche mit Warnung strikt vor criticalWeek oder {@code null}. */
        Integer firstWarningBeforeCritical() {
            return firstWarningBetween(Integer.MIN_VALUE, criticalWeek);
        }

        /** Erste Woche mit Warnung ab triggerWeek und strikt vor criticalWeek oder {@code null}. */
        Integer firstWarningFromTrigger() {
            return firstWarningBetween(triggerWeek == null ? Integer.MIN_VALUE : triggerWeek, criticalWeek);
        }

        private Integer firstWarningBetween(int fromInclusive, int toExclusive) {
            for (int i = 0; i < weeks.size(); i++) {
                if (warnings.get(i) && weeks.get(i) >= fromInclusive && weeks.get(i) < toExclusive) {
                    return weeks.get(i);
                }
            }
            return null;
        }

        boolean anyWarning() {
            return warnings.contains(Boolean.TRUE);
        }

        boolean problemCase() {
            return criticalWeek != null;
        }

        boolean normal() {
            return criticalWeek == null && scenario == Scenario.NORMAL;
        }

        boolean affectedNotCritical() {
            return criticalWeek == null && scenario != Scenario.NORMAL;
        }
    }

    /**
     * Ergebnis für eine Gruppe von Projekten.
     *
     * @param leadTimes            Vorlaufzeiten der erkannten Problemfälle (Wochen)
     * @param detectedFromTrigger  erkannte Problemfälle, wenn nur Warnungen ab triggerWeek zählen
     * @param leadTimesFromTrigger Vorlaufzeiten dazu (Wochen)
     */
    public record Result(int problemCases, int detected, List<Double> leadTimes, int detectedFromTrigger,
                         List<Double> leadTimesFromTrigger, int normalProjects, int falseAlarms,
                         int affectedProjects, int affectedWarned) {

        public double detectionRate() {
            return problemCases == 0 ? Double.NaN : (double) detected / problemCases;
        }

        public double detectionRateFromTrigger() {
            return problemCases == 0 ? Double.NaN : (double) detectedFromTrigger / problemCases;
        }

        public double meanLeadTimeFromTrigger() {
            return Stats.mean(leadTimesFromTrigger);
        }

        public double medianLeadTimeFromTrigger() {
            return Stats.median(leadTimesFromTrigger);
        }

        public double falseAlarmRate() {
            return normalProjects == 0 ? Double.NaN : (double) falseAlarms / normalProjects;
        }

        public double affectedWarnedRate() {
            return affectedProjects == 0 ? Double.NaN : (double) affectedWarned / affectedProjects;
        }

        public double meanLeadTime() {
            return Stats.mean(leadTimes);
        }

        public double medianLeadTime() {
            return Stats.median(leadTimes);
        }
    }

    private Detection() {
    }

    public static Result evaluate(List<Timeline> timelines) {
        int problems = 0;
        int detected = 0;
        List<Double> leads = new ArrayList<>();
        int detectedFromTrigger = 0;
        List<Double> leadsFromTrigger = new ArrayList<>();
        int normal = 0;
        int falseAlarms = 0;
        int affected = 0;
        int affectedWarned = 0;
        for (Timeline timeline : timelines) {
            if (timeline.problemCase()) {
                problems++;
                Integer first = timeline.firstWarningBeforeCritical();
                if (first != null) {
                    detected++;
                    leads.add((double) (timeline.criticalWeek() - first));
                }
                Integer firstFromTrigger = timeline.firstWarningFromTrigger();
                if (firstFromTrigger != null) {
                    detectedFromTrigger++;
                    leadsFromTrigger.add((double) (timeline.criticalWeek() - firstFromTrigger));
                }
            } else if (timeline.normal()) {
                normal++;
                falseAlarms += timeline.anyWarning() ? 1 : 0;
            } else {
                affected++;
                affectedWarned += timeline.anyWarning() ? 1 : 0;
            }
        }
        return new Result(problems, detected, leads, detectedFromTrigger, leadsFromTrigger, normal, falseAlarms,
                affected, affectedWarned);
    }

    /** Verläufe eines Verfahrens; für das System mit Modell und Konfiguration (Schwellen, Gewichtsfaktoren). */
    public static List<Timeline> timelines(List<ProjectHistory> histories, Method method, ModelVersion model,
                                           ConfigVersion config) {
        List<Timeline> timelines = new ArrayList<>();
        for (ProjectHistory history : histories) {
            List<Integer> weeks = new ArrayList<>();
            List<Boolean> warnings = new ArrayList<>();
            for (IndicatorSet set : history.weeks()) {
                weeks.add(set.week());
                warnings.add(warns(method, set, history.register().get(set.week()), model, config));
            }
            timelines.add(new Timeline(history.projectId(), history.truth().scenario(),
                    history.truth().triggerWeek(), history.truth().criticalWeek(),
                    weeks, warnings));
        }
        return timelines;
    }

    /** Verläufe des Systems aus bereits berechneten Scores (für viele Schwellen ohne Neuberechnung). */
    public static List<Timeline> systemTimelines(List<ProjectHistory> histories, Map<String, List<Double>> scores,
                                                 Predicate<Double> warning) {
        List<Timeline> timelines = new ArrayList<>();
        for (ProjectHistory history : histories) {
            List<Double> projectScores = scores.get(history.projectId());
            timelines.add(new Timeline(history.projectId(), history.truth().scenario(),
                    history.truth().triggerWeek(), history.truth().criticalWeek(),
                    history.weeks().stream().map(IndicatorSet::week).toList(),
                    projectScores.stream().map(warning::test).toList()));
        }
        return timelines;
    }

    private static boolean warns(Method method, IndicatorSet set, ManualRiskRating rating, ModelVersion model,
                                 ConfigVersion config) {
        return switch (method) {
            case SYSTEM_RED -> systemLevel(set, model, config) == WarningLevel.RED;
            case SYSTEM_YELLOW_OR_RED -> systemLevel(set, model, config) != WarningLevel.GREEN;
            case REFERENCE_RED -> ReferenceProcedure.classify(set) == ReferenceLevel.RED;
            case REFERENCE_YELLOW_OR_RED -> {
                ReferenceLevel level = ReferenceProcedure.classify(set);
                yield level == ReferenceLevel.RED || level == ReferenceLevel.YELLOW;
            }
            case REGISTER_HIGH -> rating == ManualRiskRating.HIGH;
            case REGISTER_MEDIUM_OR_HIGH -> rating == ManualRiskRating.HIGH || rating == ManualRiskRating.MEDIUM;
        };
    }

    private static WarningLevel systemLevel(IndicatorSet set, ModelVersion model, ConfigVersion config) {
        Map<IndicatorCode, Double> factors = config.getWeightFactors();
        return config.levelFor(RiskScorer.assess(model, factors, set).score());
    }
}
