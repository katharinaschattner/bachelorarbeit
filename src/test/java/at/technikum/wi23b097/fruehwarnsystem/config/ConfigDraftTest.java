package at.technikum.wi23b097.fruehwarnsystem.config;

import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Prüfung der Konfigurationseingaben mit deutschen Meldungen (FA-07). */
class ConfigDraftTest {

    @Test
    void defaultsAreValid() {
        assertThat(ConfigDraft.defaults().validate()).isEmpty();
        assertThat(new ConfigDraft(30.0, 60.0, 2, 5.0, Map.of(IndicatorCode.SPI, 0.0, IndicatorCode.CPI, 2.0,
                IndicatorCode.BURN, 1.3)).validate()).isEmpty();
    }

    @Test
    void invalidValuesAreRejectedWithReadableMessages() {
        assertThat(new ConfigDraft(70.0, 40.0, 3, 10.0, Map.of()).validate())
                .singleElement().asString().contains("Gelb (70) muss kleiner sein als die Schwelle Rot (40)");
        assertThat(new ConfigDraft(40.0, 120.0, 3, 10.0, Map.of()).validate())
                .anySatisfy(message -> assertThat(message).contains("Rot muss zwischen 0 und 100"));
        assertThat(new ConfigDraft(40.0, 70.0, 0, 10.0, Map.of()).validate())
                .anySatisfy(message -> assertThat(message).contains("1 bis 10 Wochen"));
        assertThat(new ConfigDraft(40.0, 70.0, 3, -1.0, Map.of()).validate())
                .anySatisfy(message -> assertThat(message).contains("Mindestanstieg"));
        assertThat(new ConfigDraft(40.0, 70.0, 3, 10.0, Map.of(IndicatorCode.ROLE_LOAD, 2.5)).validate())
                .singleElement().asString().contains("„Ressourcenengpass“ muss zwischen 0 und 2");
        assertThat(new ConfigDraft(40.0, 70.0, 3, 10.0, Map.of(IndicatorCode.ROLE_LOAD, 0.15)).validate())
                .singleElement().asString().contains("Schritten von 0,1");
        assertThat(new ConfigDraft(null, 70.0, null, 10.0, Map.of()).validate()).hasSize(2);
    }
}
