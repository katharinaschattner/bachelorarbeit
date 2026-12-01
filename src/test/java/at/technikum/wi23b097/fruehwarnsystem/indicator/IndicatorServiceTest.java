package at.technikum.wi23b097.fruehwarnsystem.indicator;

import at.technikum.wi23b097.fruehwarnsystem.data.CsvImportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Indikatoren aus dem gespeicherten Datenstand (FA-02, FA-21). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:indicatortest")
class IndicatorServiceTest {

    @Autowired
    private CsvImportService importService;
    @Autowired
    private IndicatorService indicatorService;

    @Test
    void calculatesIndicatorsForEveryProjectAndWeekAndCarriesReplacedValues() {
        importService.importDirectory(Path.of("src/test/resources/csv/valid"));

        Map<String, List<IndicatorSet>> indicators = indicatorService.calculateAll();

        assertThat(indicators).containsOnlyKeys("P001", "P002");
        assertThat(indicators.get("P001")).extracting(IndicatorSet::week).containsExactly(1, 2, 3, 4);
        // In P001 fehlt actualProgress in Woche 3 (ersetzt durch den Wert aus Woche 2)
        IndicatorValue spi = indicators.get("P001").get(2).get(IndicatorCode.SPI);
        assertThat(spi.status()).isEqualTo(IndicatorStatus.REPLACED);
        assertThat(spi.value()).isEqualTo(0.09 / 0.15);
    }
}
