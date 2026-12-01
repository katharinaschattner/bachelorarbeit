package at.technikum.wi23b097.fruehwarnsystem.data.generator;

/**
 * Getrennte Zufallsströme des Generators.
 * <p>
 * Umsetzung FA-06 / Determinismus und Nachvollziehbarkeit (TA-11): Jeder Teil des Generators zieht aus einem eigenen
 * Strom, der aus dem Seed des Datensatzes abgeleitet ist (bei projektbezogenen Strömen zusätzlich aus der
 * Projektnummer). Ändert sich ein Teil (z. B. der Einbau der Datenfehler), bleiben alle anderen Teile byte-gleich.
 */
enum RandomStream {

    /** Eckdaten der Projekte (Laufzeit, Start, Budget, Rollen, Namen) und Auswahl der Spezialrollen-Nutzer. */
    PROJECTS(1),
    /** Szenario-Zuordnung, t₀ und Stärke je Projekt. */
    SCENARIOS(2),
    /** Rauschen im Stundenbedarf je Projekt. */
    DEMAND(3),
    /** Auslastung des Rollenpools und Kapazitätseinbrüche. */
    POOL(4),
    /** Wochenverlauf je Projekt (Fortschritt, Kosten, Fehler, Änderungsanforderungen). */
    SIMULATION(5),
    /** Einträge im Risikoregister je Projekt. */
    REGISTER(6),
    /** Fehlende Messwerte in den Wochenständen. */
    MISSING_VALUES(7),
    /** Ausreißer in den Wochenständen. */
    OUTLIERS(8),
    /** Fehlende Werte in den Rollenkapazitäten. */
    CAPACITY_GAPS(9);

    private final long id;

    RandomStream(long id) {
        this.id = id;
    }

    long id() {
        return id;
    }
}
