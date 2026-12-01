package at.technikum.wi23b097.fruehwarnsystem.config;

import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Warnstufen über konfigurierbare Schwellen und Vergleich von Konfigurationen (FA-03, FA-07, TA-05). */
class ConfigVersionTest {

    private static ConfigVersion config(double yellow, double red, Map<IndicatorCode, Double> factors) {
        return new ConfigVersion(Instant.EPOCH, "test", yellow, red, 3, 10, factors);
    }

    @Test
    void levelsFollowTheThresholds() {
        ConfigVersion config = config(40, 70, Map.of());

        assertThat(config.levelFor(39.99)).isEqualTo(WarningLevel.GREEN);
        assertThat(config.levelFor(40)).isEqualTo(WarningLevel.YELLOW);
        assertThat(config.levelFor(69.99)).isEqualTo(WarningLevel.YELLOW);
        assertThat(config.levelFor(70)).isEqualTo(WarningLevel.RED);
        assertThat(config(50, 90, Map.of()).levelFor(70)).isEqualTo(WarningLevel.YELLOW);
    }

    @Test
    void missingFactorsDefaultToOneAndSettingsAreCompared() {
        ConfigVersion defaults = config(40, 70, Map.of());

        assertThat(defaults.getWeightFactors()).hasSize(IndicatorCode.values().length).containsValue(1.0);
        assertThat(defaults.hasSameSettings(config(40, 70, Map.of(IndicatorCode.SPI, 1.0)))).isTrue();
        assertThat(defaults.hasSameSettings(config(40, 70, Map.of(IndicatorCode.SPI, 1.5)))).isFalse();
        assertThat(defaults.hasSameSettings(config(45, 70, Map.of()))).isFalse();
    }

    @Test
    void invalidSettingsAreRejected() {
        assertThatThrownBy(() -> config(70, 40, Map.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> config(40, 70, Map.of(IndicatorCode.CPI, 2.5)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
