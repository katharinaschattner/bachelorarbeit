package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorSet;

/**
 * Eine Trainings- bzw. Testbeobachtung: ein Projekt in einer Woche mit Zielgröße.
 * <p>
 * Umsetzung FA-20 (teilw.) und Konzept 5.1.
 *
 * @param indicators Frühindikatoren des Projekts in dieser Woche
 * @param scenario   Szenario laut Grundwahrheit (für die Schichtung und Auswertungen)
 * @param label      1, wenn das Projekt in den nächsten Wochen (Horizont) kritisch wird, sonst 0
 */
public record Observation(IndicatorSet indicators, String scenario, int label) {

    public String projectId() {
        return indicators.projectId();
    }

    public int week() {
        return indicators.week();
    }
}
