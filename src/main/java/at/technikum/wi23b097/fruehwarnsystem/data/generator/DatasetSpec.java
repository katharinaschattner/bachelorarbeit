package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import at.technikum.wi23b097.fruehwarnsystem.domain.Role;

import java.time.LocalDate;

/**
 * Rahmen eines zu erzeugenden Datensatzes (historische Projekte oder aktuelles Portfolio).
 * <p>
 * Umsetzung TA-11.
 *
 * @param name              Name und Unterverzeichnis ({@code historical} bzw. {@code portfolio})
 * @param idPrefix          Präfix der Projekt-IDs
 * @param seed              Seed dieses Datensatzes
 * @param projectCount      Anzahl Projekte
 * @param startWeekMin      früheste Startwoche
 * @param startWeekMax      späteste Startwoche
 * @param latestTriggerWeek späteste Woche für t₀ projektbezogener Szenarien
 * @param observedWeeks     letzte exportierte Woche; 0 = vollständige Projektverläufe
 * @param bottleneckEvents  Anzahl der Kapazitätseinbrüche im Rollenpool
 * @param eventWeekMin      früheste Woche eines Kapazitätseinbruchs
 * @param eventWeekMax      späteste Woche eines Kapazitätseinbruchs
 * @param baseDate          Datum (Montag) der Woche 1
 * @param specialistRole    Rolle, die nur ein Teil der Projekte nutzt und die von den Kapazitätseinbrüchen
 *                          getroffen wird; {@code null} = alle optionalen Rollen gleich häufig, Einbruchsrolle zufällig
 * @param specialistShare   Anteil der Projekte, die die Spezialrolle nutzen (exakt, gerundet auf ganze Projekte)
 * @param exactScenarioCount {@code true}: genau round(Szenario-Anteil · Projektanzahl) Projekte erhalten ein
 *                          projektbezogenes Szenario (Portfolio); {@code false}: jedes Projekt mit dieser
 *                          Wahrscheinlichkeit (historische Projekte)
 */
record DatasetSpec(String name, String idPrefix, long seed, int projectCount, int startWeekMin, int startWeekMax,
                   int latestTriggerWeek, int observedWeeks, int bottleneckEvents, int eventWeekMin,
                   int eventWeekMax, LocalDate baseDate, Role specialistRole, double specialistShare,
                   boolean exactScenarioCount) {

    /** Anteil der Portfolio-Projekte mit der Spezialrolle Architektur (exakt, gerundet). */
    static final double PORTFOLIO_SPECIALIST_SHARE = 0.24;

    /** Durchschnittliche Projektdauer in Wochen (Mitte von 16–40). */
    private static final int MEAN_DURATION = 28;

    /**
     * Historische Projekte: vollständige Verläufe. Die Startwochen werden so gestreut, dass im Mittel
     * etwa so viele Projekte parallel laufen wie im aktuellen Portfolio.
     */
    static DatasetSpec historical(GeneratorSettings settings) {
        int parallel = Math.max(1, settings.portfolioProjects());
        int horizon = Math.max(1, Math.round((float) settings.historicalProjects() * MEAN_DURATION / parallel));
        int events = Math.max(1, Math.round((float) horizon / settings.bottleneckEveryWeeks()));
        return new DatasetSpec("historical", "H", settings.seed(), settings.historicalProjects(), 1, horizon,
                Integer.MAX_VALUE, 0, events, 5, horizon, LocalDate.of(2019, 1, 7), null, 0, false);
    }

    /**
     * Aktuelles Portfolio: laufende Projekte, beobachtet über {@code portfolioWeeks} Wochen. Szenarien und
     * Engpässe beginnen früh genug, damit sie im Beobachtungszeitraum sichtbar werden. Architektur ist hier
     * eine Spezialrolle und wird vom Kapazitätseinbruch getroffen, damit nur ein Teil des Portfolios betroffen ist
     * (Ziel: 6–9 betroffene, mindestens 10 unauffällige Projekte). Genau round(Szenario-Anteil · n) Projekte erhalten
     * ein projektbezogenes Szenario (bei 25: 9) und genau 24 % die Spezialrolle (bei 25: 6). Damit bleiben für jeden
     * Seed mindestens 25 − 9 − 6 = 10 unauffällige Projekte.
     */
    static DatasetSpec portfolio(GeneratorSettings settings) {
        int weeks = settings.portfolioWeeks();
        int events = Math.max(1, Math.round((float) weeks / settings.bottleneckEveryWeeks()));
        return new DatasetSpec("portfolio", "P", settings.seed() + 1, settings.portfolioProjects(), 1,
                Math.min(6, weeks), weeks - 6, weeks, events, Math.min(6, weeks), Math.max(6, weeks - 8),
                LocalDate.of(2026, 1, 5), Role.ARCHITECTURE, PORTFOLIO_SPECIALIST_SHARE, true);
    }
}
