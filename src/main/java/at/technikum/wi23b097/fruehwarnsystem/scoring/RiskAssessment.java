package at.technikum.wi23b097.fruehwarnsystem.scoring;

import java.util.Comparator;
import java.util.List;

/**
 * Bewertung eines Projekts in einer Woche mit vollständiger Erklärung (Konzept 5.2 und 5.3).
 * <p>
 * Umsetzung FA-08 (Beiträge summieren sich exakt: logit = b0 + Σ cᵢ), FA-10 (höchstens 5 Faktoren in der
 * Standardansicht), TA-04 (keine Bewertung ohne Erklärung), TA-05 (Modellversion je Bewertung) und TA-03.
 *
 * @param modelVersionId Modellversion, mit der bewertet wurde
 * @param intercept      b0 der Modellversion
 * @param logit          z = b0 + Σ cᵢ
 * @param score          Risikowert 100 · σ(z), zwischen 0 und 100
 * @param baseScore      Basiswert 100 · σ(b0)
 * @param contributions  Beiträge aller Indikatoren in fester Reihenfolge
 */
public record RiskAssessment(String projectId, int week, Long modelVersionId, double intercept, double logit,
                             double score, double baseScore, List<FactorContribution> contributions) {

    /** Anzahl Faktoren der Standardansicht (FA-10). */
    public static final int STANDARD_FACTORS = 5;

    public RiskAssessment {
        contributions = List.copyOf(contributions);
    }

    /** Unsicher, wenn mindestens ein Indikator nicht bewertbar ist (unbekannt oder zu wenig Historie). */
    public boolean uncertain() {
        return contributions.stream().anyMatch(contribution -> !contribution.assessable());
    }

    /** Datenqualitätswarnung, wenn mindestens ein Indikator wegen einer Datenlücke unbekannt ist (TA-03). */
    public boolean dataQualityWarning() {
        return contributions.stream().anyMatch(contribution -> contribution.indicator().isUnknown());
    }

    /** Nicht bewertbare Indikatoren (Beitrag 0); werden in der Erklärung ausdrücklich genannt. */
    public List<FactorContribution> notAssessable() {
        return contributions.stream().filter(contribution -> !contribution.assessable()).toList();
    }

    /** Die betragsmäßig größten Beiträge (bei Gleichstand in Indikatorreihenfolge), ohne Beiträge von 0. */
    public List<FactorContribution> topFactors(int max) {
        return contributions.stream()
                .filter(contribution -> contribution.contribution() != 0)
                .sorted(Comparator.comparingDouble((FactorContribution c) -> -Math.abs(c.contribution()))
                        .thenComparing(FactorContribution::code))
                .limit(max)
                .toList();
    }

    /**
     * Die stärksten risikoerhöhenden Faktoren, nach Risikopunkten absteigend (bei Gleichstand in Indikatorreihenfolge).
     * Nicht bewertbare und per Konfiguration ausgeschaltete Indikatoren (Gewichtsfaktor 0) werden übersprungen.
     * Grundlage der Treiber in der KI-Prognose und der Maßnahmenvorschläge (FA-10, FA-16).
     */
    public List<FactorContribution> strongestDrivers(int max) {
        return contributions.stream()
                .filter(contribution -> contribution.assessable() && !contribution.switchedOff()
                        && contribution.direction() == FactorContribution.Direction.INCREASES)
                .sorted(Comparator.comparingDouble((FactorContribution c) -> -c.riskPoints())
                        .thenComparing(FactorContribution::code))
                .limit(max)
                .toList();
    }

    /** Anteil der angegebenen Faktoren an der Abweichung vom Basiswert: Σ|cᵢ| / Σ|cⱼ| (0 bis 1). */
    public double explainedShare(List<FactorContribution> factors) {
        double total = contributions.stream().mapToDouble(c -> Math.abs(c.contribution())).sum();
        double explained = factors.stream().mapToDouble(c -> Math.abs(c.contribution())).sum();
        return total == 0 ? 1 : explained / total;
    }
}
