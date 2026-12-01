package at.technikum.wi23b097.fruehwarnsystem.domain;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * Gelernte Parameter eines Indikators in einer Modellversion.
 * <p>
 * Umsetzung TA-05 (Versionierung) und FA-06: Gewicht und Standardisierungsparameter gehören zur Modellversion,
 * damit jede Bewertung reproduzierbar ist.
 */
@Embeddable
public class IndicatorParameter {

    @Enumerated(EnumType.STRING)
    private IndicatorCode code;

    /** Gewicht w im Logit (für den standardisierten, risikoorientierten Wert). */
    private double weight;

    /** Mittelwert des risikoorientierten Werts in den Trainingsdaten. */
    private double mean;

    /** Standardabweichung des risikoorientierten Werts in den Trainingsdaten. */
    private double standardDeviation;

    /** Anzahl Trainingsbeobachtungen, in denen der Indikator nicht bewertbar war (mit z = 0 belegt). */
    private int imputedCount;

    protected IndicatorParameter() {
    }

    public IndicatorParameter(IndicatorCode code, double weight, double mean, double standardDeviation,
                              int imputedCount) {
        this.code = code;
        this.weight = weight;
        this.mean = mean;
        this.standardDeviation = standardDeviation;
        this.imputedCount = imputedCount;
    }

    public IndicatorCode getCode() {
        return code;
    }

    public double getWeight() {
        return weight;
    }

    public double getMean() {
        return mean;
    }

    public double getStandardDeviation() {
        return standardDeviation;
    }

    public int getImputedCount() {
        return imputedCount;
    }
}
