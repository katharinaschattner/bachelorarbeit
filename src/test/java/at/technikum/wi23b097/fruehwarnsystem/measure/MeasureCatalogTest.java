package at.technikum.wi23b097.fruehwarnsystem.measure;

import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureStrategy;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/** Maßnahmenkatalog aus JSON: Inhalt laut Vorgabe (quellenbasiert), Quellenangabe, Prüfung fehlerhafter Einträge (FA-16, FA-07). */
class MeasureCatalogTest {

    private static List<MeasureCatalogEntry> parse(String json) {
        return MeasureCatalog.parse(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), "test");
    }

    private static String catalog(String entry) {
        return "{\"measures\": [" + entry + "]}";
    }

    @Test
    void shippedCatalogContainsAllEntries() {
        MeasureCatalog catalog = new MeasureCatalog(new ClassPathResource("massnahmenkatalog.json"));

        assertThat(catalog.entries()).hasSize(20);
        assertThat(catalog.entries()).extracting(MeasureCatalogEntry::indicator)
                .containsAll(List.of(IndicatorCode.values()));
        assertThat(catalog.entries()).filteredOn(entry -> entry.indicator() == IndicatorCode.SPI)
                .extracting(MeasureCatalogEntry::strategy, MeasureCatalogEntry::minLevel)
                .containsExactly(
                        tuple(MeasureStrategy.MITIGATE, WarningLevel.YELLOW),
                        tuple(MeasureStrategy.MITIGATE, WarningLevel.RED),
                        tuple(MeasureStrategy.AVOID, WarningLevel.RED));
        assertThat(catalog.entries()).allSatisfy(entry -> assertThat(entry.source()).startsWith("PMI (2025, S. "));
        assertThat(catalog.find("M10")).hasValueSatisfying(entry -> {
            assertThat(entry.indicator()).isEqualTo(IndicatorCode.BURN);
            assertThat(entry.strategy()).isEqualTo(MeasureStrategy.TRANSFER);
            assertThat(entry.text()).startsWith("Teilleistungen mit Festpreis");
            assertThat(entry.source()).isEqualTo("PMI (2025, S. 204)");
        });
        assertThat(catalog.find("GIBT-ES-NICHT")).isEmpty();
    }

    @Test
    void readsGermanStrategyAndLevelWithOptionalSource() {
        List<MeasureCatalogEntry> entries = parse(catalog("""
                {"code": "X-1", "indicator": "CPI", "strategy": "Eskalieren", "minLevel": "rot", "text": "Melden",
                 "quelle": " PMI (2025, S. 203 f.) "},
                {"code": "X-2", "indicator": "SPI", "strategy": "übertragen", "minLevel": "GELB", "text": "Abgeben"}
                """));

        assertThat(entries).containsExactly(
                new MeasureCatalogEntry("X-1", IndicatorCode.CPI, MeasureStrategy.ESCALATE, "Melden", WarningLevel.RED,
                        "PMI (2025, S. 203 f.)"),
                new MeasureCatalogEntry("X-2", IndicatorCode.SPI, MeasureStrategy.TRANSFER, "Abgeben",
                        WarningLevel.YELLOW, null));
        assertThat(entries.getFirst().appliesAt(WarningLevel.YELLOW)).isFalse();
        assertThat(entries.getFirst().appliesAt(WarningLevel.RED)).isTrue();
    }

    @Test
    void rejectsInvalidEntriesWithGermanMessages() {
        assertThatThrownBy(() -> parse(catalog("""
                {"code": "X-1", "indicator": "CPI", "strategy": "ignorieren", "minLevel": "GELB", "text": "t"}""")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("unbekannte Strategie \"ignorieren\"");
        assertThatThrownBy(() -> parse(catalog("""
                {"code": "X-1", "indicator": "CPI", "strategy": "mindern", "minLevel": "GRUEN", "text": "t"}""")))
                .hasMessageContaining("unbekannte Mindeststufe");
        assertThatThrownBy(() -> parse(catalog("""
                {"code": "X-1", "indicator": "BUDGET", "strategy": "mindern", "minLevel": "GELB", "text": "t"}""")))
                .hasMessageContaining("unbekannter Indikator \"BUDGET\"");
        assertThatThrownBy(() -> parse(catalog("""
                {"code": "X-1", "indicator": "CPI", "strategy": "mindern", "minLevel": "GELB"}""")))
                .hasMessageContaining("Eintrag 1: Feld \"text\" fehlt");
        assertThatThrownBy(() -> parse(catalog("""
                {"code": "X-1", "indicator": "CPI", "strategy": "mindern", "minLevel": "GELB", "text": "a"},
                {"code": "X-1", "indicator": "SPI", "strategy": "mindern", "minLevel": "GELB", "text": "b"}""")))
                .hasMessageContaining("Eintrag 2: Code \"X-1\" ist doppelt");
        assertThatThrownBy(() -> parse("{\"eintraege\": []}")).hasMessageContaining("\"measures\" fehlt");
        assertThatThrownBy(() -> parse("{kein json")).hasMessageContaining("kein gültiges JSON");
    }
}
