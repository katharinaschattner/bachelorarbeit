package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Darstellung der Kennzahlen in zusammenfassung.md (TA-11). */
class SummaryReportTest {

    @Test
    void showsSpreadOnlyWhenValuesDiffer() {
        assertThat(SummaryReport.cell(new Stats.Summary(10, 0.5, 0.1, 0.25, 0.75), 10))
                .isEqualTo("0,500 ± 0,100 (0,250–0,750)");
        // gleiche Stichprobengröße in allen Seeds
        assertThat(SummaryReport.cell(new Stats.Summary(10, 500, 0, 500, 500), 10)).isEqualTo("500");
        // einzelne Messung ohne Hinweis auf fehlende Seeds
        assertThat(SummaryReport.cell(new Stats.Summary(1, 11.947, 0, 11.947, 11.947), 0)).isEqualTo("11,947");
        // Kennzahl nur in einem Teil der Seeds berechenbar
        assertThat(SummaryReport.cell(new Stats.Summary(8, 4, 1, 2, 6), 10)).isEqualTo("4 ± 1 (2–6) [n = 8]");
    }

    @Test
    void formatsGermanNumbers() {
        assertThat(SummaryReport.format(0.12345)).isEqualTo("0,123");
        assertThat(SummaryReport.format(1.2e-14)).isEqualTo("1,2e-14");
        assertThat(SummaryReport.format(341.9)).isEqualTo("341,9");
        assertThat(SummaryReport.format(Double.NaN)).isEqualTo("–");
    }
}
