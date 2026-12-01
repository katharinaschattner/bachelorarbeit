package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import java.util.List;

/**
 * Definition des kritischen Zustands (Konzept 5.1): SPI &lt; 0,80 oder CPI &lt; 0,80 oder DEFECT_BACKLOG &gt; 2,0.
 * <p>
 * Umsetzung TA-11: Grundlage der Grundwahrheit {@code criticalWeek}. Die Indikatoren werden hier nur in der
 * für die Grundwahrheit nötigen Form berechnet; die vollständige Indikatorberechnung liegt im Paket
 * {@code indicator}.
 *
 * @param spiThreshold           kritisch, wenn SPI darunter liegt
 * @param cpiThreshold           kritisch, wenn CPI darunter liegt
 * @param defectBacklogThreshold kritisch, wenn DEFECT_BACKLOG darüber liegt
 */
public record CriticalStateRule(double spiThreshold, double cpiThreshold, double defectBacklogThreshold) {

    public static final CriticalStateRule DEFAULT = new CriticalStateRule(0.80, 0.80, 2.0);

    /** Anzahl der ersten Projektwochen, die die Basis für DEFECT_BACKLOG bilden. */
    public static final int DEFECT_BASELINE_WEEKS = 4;

    /**
     * Erste Projektwoche (1-basiert), in der der kritische Zustand erreicht ist, oder {@code null}.
     * Geprüft wird erst nach den Basiswochen von DEFECT_BACKLOG.
     */
    public Integer firstCriticalProjectWeek(List<WeekValues> weeks, double budget) {
        double baseline = defectBaseline(weeks);
        for (int i = DEFECT_BASELINE_WEEKS; i < weeks.size(); i++) {
            if (isCritical(weeks.get(i), budget, baseline)) {
                return i + 1;
            }
        }
        return null;
    }

    public boolean isCritical(WeekValues week, double budget, double defectBaseline) {
        return spi(week) < spiThreshold || cpi(week, budget) < cpiThreshold
                || defectBacklog(week, defectBaseline) > defectBacklogThreshold;
    }

    /** Mittelwert der offenen Fehler in den ersten Projektwochen (Nenner von DEFECT_BACKLOG). */
    public static double defectBaseline(List<WeekValues> weeks) {
        return weeks.stream().limit(DEFECT_BASELINE_WEEKS).mapToInt(WeekValues::openDefects).average().orElse(0);
    }

    static double spi(WeekValues week) {
        return week.actualProgress() / week.plannedProgress();
    }

    static double cpi(WeekValues week, double budget) {
        return week.actualProgress() * budget / week.actualCost();
    }

    static double defectBacklog(WeekValues week, double defectBaseline) {
        return week.openDefects() / Math.max(1, defectBaseline);
    }
}
