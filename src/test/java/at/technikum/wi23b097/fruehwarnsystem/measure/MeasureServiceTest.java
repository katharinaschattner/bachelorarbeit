package at.technikum.wi23b097.fruehwarnsystem.measure;

import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntryRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureDecision;
import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureDecisionRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureStrategy;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Entscheidungen über Maßnahmenvorschläge: Regeln, Speicherung, Audit-Log (FA-16, TA-06, TA-10). */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:measureservicetest",
        "app.startup.import-portfolio=false", "app.startup.train-model=false"})
class MeasureServiceTest {

    @Autowired
    private MeasureService service;
    @Autowired
    private AuditEntryRepository auditRepository;
    @Autowired
    private MeasureDecisionRepository decisionRepository;

    @Test
    void adoptStoresDecisionWithCatalogSnapshotAndWritesAuditEntry() {
        MeasureDecision decision = service.adopt("P101", 7, "M07", ActorRole.PROJECT_LEAD, "  ");

        assertThat(decision.getId()).isNotNull();
        assertThat(decision.getDecision()).isEqualTo(MeasureDecision.Decision.ADOPTED);
        assertThat(decision.getIndicator()).isEqualTo(IndicatorCode.CPI);
        assertThat(decision.getStrategy()).isEqualTo(MeasureStrategy.ACCEPT);
        assertThat(decision.getMeasureText()).isEqualTo("Abweichung bewusst akzeptieren und über die "
                + "Kontingenzreserve abdecken; regelmäßig überprüfen.");
        assertThat(decision.getReason()).isNull();
        assertThat(decision.getRole()).isEqualTo(ActorRole.PROJECT_LEAD);
        assertThat(service.decisions("P101", 7)).extracting(MeasureDecision::getMeasureCode).containsExactly("M07");
        assertThat(service.decisions("P101", 8)).isEmpty();

        List<AuditEntry> entries = auditRepository.findAll().stream()
                .filter(entry -> "Maßnahme M07".equals(entry.getObjectRef())).toList();
        assertThat(entries).singleElement().satisfies(entry -> {
            assertThat(entry.getCategory()).isEqualTo(AuditEntry.Category.USER_ACTION);
            assertThat(entry.getProjectId()).isEqualTo("P101");
            assertThat(entry.getActorRole()).isEqualTo(ActorRole.PROJECT_LEAD);
            assertThat(entry.getMessage()).contains("übernommen", "Woche 7", "akzeptieren",
                    "keine Maßnahme ausgelöst");
        });
    }

    @Test
    void dismissRequiresReasonOfTenCharacters() {
        assertThatThrownBy(() -> service.dismiss("P102", 3, "M01", ActorRole.PMO, " zu kurz "))
                .isInstanceOf(MeasureDecisionException.class).hasMessageContaining("mindestens 10 Zeichen");

        MeasureDecision decision = service.dismiss("P102", 3, "M01", ActorRole.PMO, "Meilensteine bereits geprüft");

        assertThat(decision.getDecision()).isEqualTo(MeasureDecision.Decision.DISMISSED);
        assertThat(decision.getReason()).isEqualTo("Meilensteine bereits geprüft");
    }

    @Test
    void onlyOneDecisionPerProjectWeekAndCode() {
        service.adopt("P103", 4, "M08", ActorRole.PMO, null);

        assertThatThrownBy(() -> service.dismiss("P103", 4, "M08", ActorRole.PMO, "doch nicht sinnvoll"))
                .isInstanceOf(MeasureDecisionException.class).hasMessageContaining("bereits entschieden");
        assertThat(service.adopt("P103", 5, "M08", ActorRole.PMO, null).getWeek()).isEqualTo(5);
    }

    @Test
    void requiresRoleAndKnownCode() {
        assertThatThrownBy(() -> service.adopt("P104", 1, "M01", null, null))
                .isInstanceOf(MeasureDecisionException.class).hasMessageContaining("Rolle");
        assertThatThrownBy(() -> service.adopt("P104", 1, "GIBT-ES-NICHT", ActorRole.PMO, null))
                .isInstanceOf(MeasureDecisionException.class).hasMessageContaining("nicht im Katalog");
    }

    @Test
    void decisionsWithCodesOfTheFormerCatalogStayReadable() {
        decisionRepository.save(new MeasureDecision("P105", 6, "CPI-2", IndicatorCode.CPI, MeasureStrategy.AVOID,
                "Nicht beauftragte Zusatzleistungen stoppen", MeasureDecision.Decision.ADOPTED, null, ActorRole.PMO,
                Instant.EPOCH));

        assertThat(service.decisions("P105", 6)).singleElement().satisfies(decision -> {
            assertThat(decision.getMeasureCode()).isEqualTo("CPI-2");
            assertThat(decision.getMeasureText()).isEqualTo("Nicht beauftragte Zusatzleistungen stoppen");
        });
        // Der alte Code steht nicht mehr im Katalog, neue Entscheidungen dazu sind nicht möglich
        assertThatThrownBy(() -> service.adopt("P105", 7, "CPI-2", ActorRole.PMO, null))
                .hasMessageContaining("nicht im Katalog");
    }
}
