package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.nio.file.Path;

/**
 * Einstellungen der Evaluation H1–H4 und TA-08 (Präfix {@code app.evaluation}).
 * <p>
 * Umsetzung TA-11 (Evaluationsmodus) und TA-08. Gestartet wird mit {@code --app.evaluation.run=true}.
 *
 * @param run                 Evaluation beim Start ausführen
 * @param outputDirectory     Ausgabeverzeichnis
 * @param seeds               Anzahl Seeds (Standard 10)
 * @param firstSeed           erster Seed; die weiteren sind firstSeed + 1, + 2, …
 * @param repeatabilitySample H1 a: Anzahl Testbeobachtungen je Seed
 * @param repeatabilityRuns   H1 a: Wiederholungen je Beobachtung
 * @param robustnessSample    H1 b / H2: Anzahl Testbeobachtungen je Seed
 * @param robustnessRuns      H1 b / H2: gestörte Wiederholungen je Beobachtung
 * @param noise               H1 b: multiplikatives, gleichverteiltes Rauschen auf die Rohwerte der Indikatoren (±)
 * @param nearScore           H1 b: Abstand zum Schwellenwert (Punkte), ab dem eine Systembewertung „nahe“ ist
 * @param nearReferenceShare  H1 b: relativer Abstand zu einer Ampelschwelle, ab dem eine Beobachtung „nahe“ ist
 * @param runtimeRuns         TA-08: Anzahl Messläufe
 * @param runtimeProjects     TA-08: Anzahl Projekte
 */
@ConfigurationProperties(prefix = "app.evaluation")
public record EvaluationSettings(
        @DefaultValue("false") boolean run,
        @DefaultValue("./eval") Path outputDirectory,
        @DefaultValue("10") int seeds,
        @DefaultValue("42") long firstSeed,
        @DefaultValue("100") int repeatabilitySample,
        @DefaultValue("100") int repeatabilityRuns,
        @DefaultValue("500") int robustnessSample,
        @DefaultValue("100") int robustnessRuns,
        @DefaultValue("0.02") double noise,
        @DefaultValue("5") double nearScore,
        @DefaultValue("0.05") double nearReferenceShare,
        @DefaultValue("20") int runtimeRuns,
        @DefaultValue("50") int runtimeProjects) {

    public static EvaluationSettings defaults(Path outputDirectory) {
        return new EvaluationSettings(true, outputDirectory, 10, 42, 100, 100, 500, 100, 0.02, 5, 0.05, 20, 50);
    }
}
