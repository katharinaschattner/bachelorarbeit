package at.technikum.wi23b097.fruehwarnsystem.domain;

/**
 * Messwerte eines Wochenstands mit CSV-Spaltenname, fachlicher Bezeichnung und Wertebereich.
 * <p>
 * Umsetzung TA-02 (einheitliches Datenmodell) und TA-01 (CSV-Format). Der Rollenbedarf ist je Rolle
 * eine eigene Spalte.
 */
public enum SnapshotField {

    PLANNED_PROGRESS("plannedProgress", "geplanter Fertigstellungsgrad", ValueKind.SHARE, null),
    ACTUAL_PROGRESS("actualProgress", "tatsächlicher Fertigstellungsgrad", ValueKind.SHARE, null),
    ACTUAL_COST("actualCost", "bisherige Kosten", ValueKind.AMOUNT, null),
    OPEN_DEFECTS("openDefects", "offene Fehler", ValueKind.COUNT, null),
    NEW_DEFECTS("newDefects", "neue Fehler", ValueKind.COUNT, null),
    CLOSED_DEFECTS("closedDefects", "behobene Fehler", ValueKind.COUNT, null),
    CHANGE_REQUESTS("changeRequests", "neue Änderungsanforderungen", ValueKind.COUNT, null),
    DEMAND_DEVELOPMENT("demandDevelopment", "Bedarf Entwicklung (h)", ValueKind.AMOUNT, Role.DEVELOPMENT),
    DEMAND_TEST("demandTest", "Bedarf Test (h)", ValueKind.AMOUNT, Role.TEST),
    DEMAND_ARCHITECTURE("demandArchitecture", "Bedarf Architektur (h)", ValueKind.AMOUNT, Role.ARCHITECTURE),
    DEMAND_OPERATIONS("demandOperations", "Bedarf Betrieb (h)", ValueKind.AMOUNT, Role.OPERATIONS);

    private final String column;
    private final String label;
    private final ValueKind kind;
    private final Role role;

    SnapshotField(String column, String label, ValueKind kind, Role role) {
        this.column = column;
        this.label = label;
        this.kind = kind;
        this.role = role;
    }

    /** Spaltenname in der CSV-Datei. */
    public String getColumn() {
        return column;
    }

    /** Fachliche Bezeichnung für die Oberfläche. */
    public String getLabel() {
        return label;
    }

    public ValueKind getKind() {
        return kind;
    }

    /** Rolle bei Bedarfsfeldern, sonst {@code null}. */
    public Role getRole() {
        return role;
    }

    /** Liefert das Bedarfsfeld zu einer Rolle. */
    public static SnapshotField demandOf(Role role) {
        for (SnapshotField field : values()) {
            if (field.role == role) {
                return field;
            }
        }
        throw new IllegalArgumentException("Kein Bedarfsfeld für Rolle " + role);
    }
}
