package at.technikum.wi23b097.fruehwarnsystem.config;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.Map;

/**
 * Fachliche Konfiguration aus {@code application.properties} (Präfix {@code app.config}).
 * <p>
 * Umsetzung FA-03, FA-05 und FA-07 (ohne Programmänderung anpassbar). Daraus wird beim Start eine
 * {@link at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion} angelegt, wenn sie von der neuesten Version
 * abweicht. Danach wird die Konfiguration in der Ansicht „Konfiguration“ bearbeitet ({@code ConfigService});
 * {@code application.properties} liefert nur die Startwerte.
 *
 * @param yellowThreshold  Score ab dem Wert Gelb (Standard 40)
 * @param redThreshold     Score ab dem Wert Rot (Standard 70)
 * @param trendWeeks       aufeinanderfolgende Anstiege für das Trend-Kennzeichen (Standard 3)
 * @param trendMinIncrease Mindestanstieg in Punkten über diese Wochen (Standard 10)
 * @param weightFactors    Gewichtsfaktoren je Indikator (Standard 1, Bereich 0–2)
 */
@ConfigurationProperties(prefix = "app.config")
public record ConfigSettings(
        @DefaultValue("40") double yellowThreshold,
        @DefaultValue("70") double redThreshold,
        @DefaultValue("3") int trendWeeks,
        @DefaultValue("10") double trendMinIncrease,
        Map<IndicatorCode, Double> weightFactors) {

    public ConfigSettings {
        weightFactors = weightFactors == null ? Map.of() : Map.copyOf(weightFactors);
    }

    public static ConfigSettings defaults() {
        return new ConfigSettings(40, 70, 3, 10, Map.of());
    }
}
