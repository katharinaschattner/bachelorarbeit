package at.technikum.wi23b097.fruehwarnsystem.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * Strategie der Risikobehandlung nach PMBOK für negative Risiken (Bedrohungen).
 * <p>
 * Grundlage der Maßnahmenvorschläge (Prozessschritt P4 Risikobehandlung, FA-16). Im Maßnahmenkatalog steht die
 * deutsche Bezeichnung, z. B. „mindern“.
 */
public enum MeasureStrategy {

    AVOID("vermeiden"),
    TRANSFER("übertragen"),
    MITIGATE("mindern"),
    ACCEPT("akzeptieren"),
    ESCALATE("eskalieren");

    private final String label;

    MeasureStrategy(String label) {
        this.label = label;
    }

    /** Fachliche Bezeichnung, z. B. „mindern“. */
    public String getLabel() {
        return label;
    }

    /** Strategie zur deutschen Bezeichnung im Katalog (Groß-/Kleinschreibung egal). */
    public static Optional<MeasureStrategy> fromLabel(String label) {
        return Arrays.stream(values()).filter(strategy -> strategy.label.equalsIgnoreCase(label)).findFirst();
    }
}
