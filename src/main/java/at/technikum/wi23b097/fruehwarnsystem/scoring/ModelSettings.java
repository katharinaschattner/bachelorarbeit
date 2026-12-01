package at.technikum.wi23b097.fruehwarnsystem.scoring;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Trainingseinstellungen der logistischen Regression (Präfix {@code app.model} in {@code application.properties}).
 * <p>
 * Umsetzung FA-06 (Determinismus) und TA-05: Alle Werte werden mit der Modellversion gespeichert.
 * Die Klassengewichte werden nicht eingestellt, sondern aus den Trainingsdaten „ausgeglichen“ berechnet
 * (siehe {@link LogisticRegression}).
 *
 * @param seed          Seed der Aufteilung in Training und Test (Standard 42)
 * @param learningRate  Lernrate des Gradientenabstiegs
 * @param iterations    feste Anzahl der Iterationen
 * @param l2Strength    Stärke der L2-Regularisierung (gilt nicht für den Achsenabschnitt b0)
 * @param horizonWeeks  Vorhersagehorizont: Label = 1, wenn das Projekt in t+1 … t+horizonWeeks kritisch wird
 * @param testShare     Anteil der Testprojekte (je Szenario)
 */
@ConfigurationProperties(prefix = "app.model")
public record ModelSettings(
        @DefaultValue("42") long seed,
        @DefaultValue("0.1") double learningRate,
        @DefaultValue("3000") int iterations,
        @DefaultValue("0.1") double l2Strength,
        @DefaultValue("4") int horizonWeeks,
        @DefaultValue("0.3") double testShare) {

    public static final double DEFAULT_LEARNING_RATE = 0.1;
    public static final int DEFAULT_ITERATIONS = 3000;
    /**
     * L2 = 0,1 (Konzept 5.2): verteilt das Gewicht auf korrelierte Indikatoren (SPI, CPI, BURN), sodass kein
     * ausgerichteter Indikator ein negatives Gewicht erhält; die Vorhersagegüte bleibt praktisch gleich.
     */
    public static final double DEFAULT_L2_STRENGTH = 0.1;

    /** Standardeinstellungen laut Konzept (für Tests und Aufrufe ohne Spring). */
    public static ModelSettings defaults() {
        return new ModelSettings(42, DEFAULT_LEARNING_RATE, DEFAULT_ITERATIONS, DEFAULT_L2_STRENGTH, 4, 0.3);
    }
}
