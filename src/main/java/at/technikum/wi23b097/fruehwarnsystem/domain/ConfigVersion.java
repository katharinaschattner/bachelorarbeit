package at.technikum.wi23b097.fruehwarnsystem.domain;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Version der fachlichen Konfiguration: Schwellen der Warnstufen, Trend-Regel und Gewichtsfaktoren.
 * <p>
 * Umsetzung FA-03 (Warnstufen über Schwellen), FA-05 (Trend-Regel), FA-07 (Gewichte und Schwellen ohne
 * Programmänderung anpassbar) und TA-05 (jede Änderung erzeugt eine neue Version; jede Bewertung speichert ihre
 * Version). Eine Version wird nach dem Anlegen nicht mehr verändert.
 */
@Entity
public class ConfigVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Instant createdAt;

    /** Herkunft, z. B. „application.properties“, „Oberfläche“ oder „Wiederherstellung von Version 2“. */
    private String source;

    /** Rolle, die die Version angelegt hat (TA-10: keine Person); {@code null} bei Startwerten. */
    @Enumerated(EnumType.STRING)
    private ActorRole createdByRole;

    /** Begründung der Änderung; {@code null} bei Startwerten. */
    @Column(length = 2000)
    private String reason;

    /** Score ab dem Wert ist Gelb. */
    private double yellowThreshold;

    /** Score ab dem Wert ist Rot. */
    private double redThreshold;

    /** Anzahl aufeinanderfolgender Anstiege für das Trend-Kennzeichen. */
    private int trendWeeks;

    /** Mindestanstieg (Punkte) über diese Wochen für das Trend-Kennzeichen. */
    private double trendMinIncrease;

    /** Faktor je Indikator (Konzept 5.4: w' = Faktor · w), Bereich 0–2, Standard 1. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "config_weight_factor")
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "indicator")
    @Column(name = "factor")
    private Map<IndicatorCode, Double> weightFactors = new EnumMap<>(IndicatorCode.class);

    protected ConfigVersion() {
    }

    public ConfigVersion(Instant createdAt, String source, double yellowThreshold, double redThreshold,
                         int trendWeeks, double trendMinIncrease, Map<IndicatorCode, Double> weightFactors) {
        this(createdAt, source, null, null, yellowThreshold, redThreshold, trendWeeks, trendMinIncrease,
                weightFactors);
    }

    public ConfigVersion(Instant createdAt, String source, ActorRole createdByRole, String reason,
                         double yellowThreshold, double redThreshold, int trendWeeks, double trendMinIncrease,
                         Map<IndicatorCode, Double> weightFactors) {
        this.createdByRole = createdByRole;
        this.reason = reason;
        if (!(0 <= yellowThreshold && yellowThreshold < redThreshold && redThreshold <= 100)) {
            throw new IllegalArgumentException("Schwellen müssen 0 ≤ Gelb < Rot ≤ 100 erfüllen");
        }
        if (trendWeeks < 1 || trendMinIncrease < 0) {
            throw new IllegalArgumentException("Trend-Regel ungültig");
        }
        this.createdAt = createdAt;
        this.source = source;
        this.yellowThreshold = yellowThreshold;
        this.redThreshold = redThreshold;
        this.trendWeeks = trendWeeks;
        this.trendMinIncrease = trendMinIncrease;
        for (IndicatorCode code : IndicatorCode.values()) {
            double factor = weightFactors.getOrDefault(code, 1.0);
            if (factor < 0 || factor > 2) {
                throw new IllegalArgumentException("Gewichtsfaktor für " + code + " muss zwischen 0 und 2 liegen");
            }
            this.weightFactors.put(code, factor);
        }
    }

    /** Warnstufe zu einem Score (FA-03). */
    public WarningLevel levelFor(double score) {
        if (score >= redThreshold) {
            return WarningLevel.RED;
        }
        return score >= yellowThreshold ? WarningLevel.YELLOW : WarningLevel.GREEN;
    }

    /** {@code true}, wenn die fachlichen Einstellungen gleich sind (Herkunft und Zeitpunkt zählen nicht). */
    public boolean hasSameSettings(ConfigVersion other) {
        return yellowThreshold == other.yellowThreshold && redThreshold == other.redThreshold
                && trendWeeks == other.trendWeeks && trendMinIncrease == other.trendMinIncrease
                && getWeightFactors().equals(other.getWeightFactors());
    }

    public Long getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getSource() {
        return source;
    }

    public ActorRole getCreatedByRole() {
        return createdByRole;
    }

    public String getReason() {
        return reason;
    }

    /** Gewichtsfaktor eines Indikators (Standard 1). */
    public double factor(IndicatorCode code) {
        return weightFactors.getOrDefault(code, 1.0);
    }

    public double getYellowThreshold() {
        return yellowThreshold;
    }

    public double getRedThreshold() {
        return redThreshold;
    }

    public int getTrendWeeks() {
        return trendWeeks;
    }

    public double getTrendMinIncrease() {
        return trendMinIncrease;
    }

    public Map<IndicatorCode, Double> getWeightFactors() {
        return Collections.unmodifiableMap(new EnumMap<>(weightFactors));
    }
}
