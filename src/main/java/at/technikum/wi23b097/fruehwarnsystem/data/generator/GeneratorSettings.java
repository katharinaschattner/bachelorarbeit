package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.nio.file.Path;

/**
 * Einstellungen des synthetischen Datengenerators (Präfix {@code app.generator} in
 * {@code application.properties}).
 * <p>
 * Umsetzung TA-10 und TA-11; Determinismus über den festen Seed (Standard 42).
 *
 * @param seed                 Seed; der historische Datensatz nutzt {@code seed}, das Portfolio {@code seed + 1}
 * @param outputDirectory      Zielverzeichnis; darunter entstehen {@code historical/} und {@code portfolio/}
 * @param historicalProjects   Anzahl historischer Projekte (Training/Test)
 * @param portfolioProjects    Anzahl parallel laufender Projekte im aktuellen Portfolio
 * @param portfolioWeeks       beobachtete Wochen des aktuellen Portfolios
 * @param projectScenarioShare Wahrscheinlichkeit, dass ein Projekt eines der projektbezogenen
 *                             Problemszenarien erhält (Engpässe kommen zusätzlich aus dem Rollenpool);
 *                             0,37 ergibt zusammen mit den Engpässen ca. 40 % Problemfälle
 * @param bottleneckEveryWeeks durchschnittlicher Abstand zwischen Kapazitätseinbrüchen im Rollenpool (Wochen)
 * @param missingValueRate     Anteil zufällig gelöschter Messwerte
 * @param outlierRate          Anteil der Wochenzeilen mit einem eingebauten Ausreißer
 */
@ConfigurationProperties(prefix = "app.generator")
public record GeneratorSettings(
        @DefaultValue("42") long seed,
        @DefaultValue("./data/generated") Path outputDirectory,
        @DefaultValue("300") int historicalProjects,
        @DefaultValue("25") int portfolioProjects,
        @DefaultValue("20") int portfolioWeeks,
        @DefaultValue("0.37") double projectScenarioShare,
        @DefaultValue("40") int bottleneckEveryWeeks,
        @DefaultValue("0.02") double missingValueRate,
        @DefaultValue("0.005") double outlierRate) {

    /** Standardeinstellungen laut Konzept (für Tests und Aufrufe ohne Spring). */
    public static GeneratorSettings defaults() {
        return new GeneratorSettings(42, Path.of("./data/generated"), 300, 25, 20, 0.37, 40, 0.02, 0.005);
    }

    public GeneratorSettings withSeed(long newSeed) {
        return new GeneratorSettings(newSeed, outputDirectory, historicalProjects, portfolioProjects,
                portfolioWeeks, projectScenarioShare, bottleneckEveryWeeks, missingValueRate, outlierRate);
    }
}
