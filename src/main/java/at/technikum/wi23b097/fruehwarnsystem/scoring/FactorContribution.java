package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorValue;

import java.util.Locale;

/**
 * Beitrag eines Indikators zum Risikowert (Konzept 5.3).
 * <p>
 * Umsetzung FA-08 (Einflussfaktoren mit Beitrag), FA-21 (Status und Hinweise des Indikators) und TA-03
 * (nicht bewertbare Indikatoren tragen 0 bei und werden ausdrücklich ausgewiesen).
 *
 * @param indicator    Indikatorwert mit Rohwert, Status und Hinweisen
 * @param z            standardisierter Wert (0, wenn nicht bewertbar)
 * @param weight       wirksames Gewicht w' = Gewichtsfaktor · w aus der Modellversion
 * @param weightFactor Gewichtsfaktor aus der Konfiguration (1 = gelerntes Gewicht, 0 = ausgeschaltet; FA-07)
 * @param contribution Beitrag cᵢ = wᵢ · zᵢ in Logit-Punkten
 * @param riskPoints   Anteil an der Abweichung vom Basiswert in Risikopunkten (mit Vorzeichen):
 *                     cᵢ × (Score − Basiswert) / (Logit − b0)
 */
public record FactorContribution(IndicatorValue indicator, double z, double weight, double weightFactor,
                                 double contribution, double riskPoints) {

    /** Richtung des Einflusses. */
    public enum Direction {
        INCREASES("erhöht das Risiko"), DECREASES("senkt das Risiko"), NONE("ohne Einfluss");

        private final String label;

        Direction(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public IndicatorCode code() {
        return indicator.code();
    }

    /** Per Konfiguration ausgeschaltet (Gewichtsfaktor 0); trägt nichts bei, ist aber nicht „unbewertbar“. */
    public boolean switchedOff() {
        return weightFactor == 0;
    }

    /**
     * Hinweis zur Gewichtsanpassung, z. B. „Gewicht per Konfiguration auf 50 % reduziert“; {@code null} bei Faktor 1.
     */
    public String weightNote() {
        if (weightFactor == 1) {
            return null;
        }
        if (switchedOff()) {
            return "per Konfiguration ausgeschaltet";
        }
        return String.format(Locale.GERMANY, "Gewicht per Konfiguration auf %.0f %% %s", 100 * weightFactor,
                weightFactor < 1 ? "reduziert" : "erhöht");
    }

    /** Bewertbar, wenn der Indikator einen Wert hat (nicht unbekannt und nicht „zu wenig Historie“). */
    public boolean assessable() {
        return indicator.hasValue();
    }

    public Direction direction() {
        if (contribution > 0) {
            return Direction.INCREASES;
        }
        return contribution < 0 ? Direction.DECREASES : Direction.NONE;
    }
}
