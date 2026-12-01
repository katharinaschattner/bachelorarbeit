package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.ReferenceLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.Role;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Filter der Portfolio-Übersicht (FA-12, FA-14). */
class PortfolioFilterTest {

    private static ProjectRow row(String id, String name, WarningLevel level, int openAlerts, boolean trend) {
        return new ProjectRow(id, name, "Kunde A", level, 50, trend, null, null, openAlerts, 3, 20, false, null,
                false, null, ReferenceLevel.GREEN);
    }

    private final List<ProjectRow> rows = List.of(
            row("P001", "Kundenportal", WarningLevel.RED, 2, true),
            row("P002", "ERP-Migration", WarningLevel.YELLOW, 0, false),
            row("P003", "Datenplattform", WarningLevel.GREEN, 1, false));

    @Test
    void noFilterKeepsAllRows() {
        assertThat(PortfolioFilter.none().apply(rows)).hasSize(3);
    }

    @Test
    void filtersByLevelAlertsTrendAndText() {
        assertThat(new PortfolioFilter(Set.of(WarningLevel.RED, WarningLevel.YELLOW), false, false, "", null, Set.of())
                .apply(rows)).extracting(ProjectRow::projectId).containsExactly("P001", "P002");
        assertThat(new PortfolioFilter(Set.of(), true, false, "", null, Set.of()).apply(rows))
                .extracting(ProjectRow::projectId).containsExactly("P001", "P003");
        assertThat(new PortfolioFilter(Set.of(), false, true, "", null, Set.of()).apply(rows))
                .extracting(ProjectRow::projectId).containsExactly("P001");
        assertThat(new PortfolioFilter(Set.of(), false, false, "  erp ", null, Set.of()).apply(rows))
                .extracting(ProjectRow::projectId).containsExactly("P002");
        assertThat(new PortfolioFilter(Set.of(), false, false, "p003", null, Set.of()).apply(rows))
                .extracting(ProjectRow::projectId).containsExactly("P003");
    }

    @Test
    void roleFilterShowsOnlyProjectsOfTheRole() {
        PortfolioFilter filter = new PortfolioFilter(Set.of(), false, false, "", Role.ARCHITECTURE, Set.of("P002", "P003"));

        assertThat(filter.apply(rows)).extracting(ProjectRow::projectId).containsExactly("P002", "P003");
    }
}
