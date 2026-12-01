package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.alert.AlertService;
import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureDecision;
import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureStrategy;
import at.technikum.wi23b097.fruehwarnsystem.measure.MeasureCatalogEntry;
import at.technikum.wi23b097.fruehwarnsystem.measure.MeasureService;
import at.technikum.wi23b097.fruehwarnsystem.measure.MeasureSuggester.Overview;
import at.technikum.wi23b097.fruehwarnsystem.measure.MeasureSuggester.Suggestion;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Bereich „Maßnahmenvorschläge“ der Projektdetailansicht mit den Aktionen „Übernehmen“ und „Verwerfen“.
 * <p>
 * Umsetzung FA-16 (Vorschläge zur Risikobehandlung; der Mensch entscheidet, das System löst nichts aus), FA-10
 * (Bezug auf die Haupttreiber; unter jeder Maßnahme klein die Quelle aus dem Katalog) und TA-10 (Rolle statt Name, über {@link JustificationDialog} wie bei Alerts). Die
 * Auswahl liegt in {@code MeasureSuggester}, die Regeln prüft {@link MeasureService}.
 */
class MeasurePanel extends VerticalLayout {

    static final String HINT = "Auswahl anhand der vom KI-Modell ermittelten Haupttreiber; Maßnahmen aus einem "
            + "Katalog nach PMBOK-Strategien. Die Entscheidung liegt bei Ihnen.";

    private static final Locale GERMAN = Locale.GERMANY;
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", GERMAN).withZone(ZoneId.systemDefault());

    private final MeasureService service;
    private final String projectId;
    private final int week;
    private final String weekLabel;
    private final Runnable onChange;

    /**
     * @param weekLabel Beschriftung der Woche für Dialogtitel, z. B. „KW 21/2026“
     * @param onChange  wird nach einer gespeicherten Entscheidung aufgerufen (Ansicht neu laden)
     */
    MeasurePanel(MeasureService service, String projectId, int week, String weekLabel, Overview overview,
                 Runnable onChange) {
        this.service = service;
        this.projectId = projectId;
        this.week = week;
        this.weekLabel = weekLabel;
        this.onChange = onChange;
        setPadding(false);
        setSpacing(false);
        addClassName("measure-panel");

        HorizontalLayout heading = new HorizontalLayout(new H3("Maßnahmenvorschläge"), AiLabels.badge("Auswahl über "
                + "KI-Haupttreiber"));
        heading.setDefaultVerticalComponentAlignment(Alignment.BASELINE);
        Paragraph hint = new Paragraph(HINT);
        hint.addClassName("secondary-text");
        add(heading, hint);

        if (overview.green()) {
            add(new Paragraph("Warnstufe Grün: Es werden keine Maßnahmen vorgeschlagen."));
        } else if (overview.suggestions().isEmpty()) {
            add(new Paragraph("In dieser Woche erhöht kein bewertbarer Faktor das Risiko; es gibt keine Vorschläge."));
        } else {
            add(suggestionGrid(overview));
        }
        if (!overview.otherDecisions().isEmpty()) {
            add(new Span("Weitere Entscheidungen dieser Woche (Maßnahme wird aktuell nicht vorgeschlagen):"));
            UnorderedList list = new UnorderedList();
            overview.otherDecisions().forEach(decision -> list.add(new ListItem(decision.getMeasureCode() + " „"
                    + decision.getMeasureText() + "“ – " + statusText(decision))));
            add(list);
        }
    }

    private Grid<Suggestion> suggestionGrid(Overview overview) {
        Grid<Suggestion> grid = new Grid<>();
        grid.addColumn(suggestion -> String.format(GERMAN, "%s (%+.1f Punkte)", suggestion.driverLabel(),
                suggestion.driverPoints())).setHeader(AiLabels.header("Treiber")).setWidth("14rem").setFlexGrow(0);
        grid.addComponentColumn(suggestion -> strategyChip(suggestion.entry().strategy())).setHeader("Strategie")
                .setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(suggestion -> measureCell(suggestion.entry())).setHeader("Maßnahme").setFlexGrow(3);
        grid.addComponentColumn(this::decisionCell).setHeader("Entscheidung").setWidth("19rem").setFlexGrow(0);
        grid.setItems(overview.suggestions());
        grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT, GridVariant.LUMO_COMPACT);
        grid.setAllRowsVisible(true);
        return grid;
    }

    private Component decisionCell(Suggestion suggestion) {
        if (suggestion.decided()) {
            Span status = new Span(statusText(suggestion.decision()));
            status.addClassName(suggestion.decision().getDecision() == MeasureDecision.Decision.ADOPTED
                    ? "measure-adopted" : "measure-dismissed");
            return status;
        }
        Button adopt = new Button("Übernehmen", event -> openDialog(suggestion, true));
        adopt.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_SUCCESS);
        Button dismiss = new Button("Verwerfen", event -> openDialog(suggestion, false));
        dismiss.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_ERROR);
        HorizontalLayout actions = new HorizontalLayout(adopt, dismiss);
        actions.setSpacing(false);
        actions.getStyle().set("gap", "var(--lumo-space-xs)").set("flex-wrap", "wrap");
        return actions;
    }

    private void openDialog(Suggestion suggestion, boolean adopt) {
        String code = suggestion.entry().code();
        String label = adopt ? "Übernehmen" : "Verwerfen";
        String textLabel = adopt ? "Kommentar (optional)"
                : "Begründung (Pflicht, mind. " + AlertService.MIN_REASON_LENGTH + " Zeichen)";
        new JustificationDialog(label + ": Maßnahme " + code + " (" + projectId + ", " + weekLabel + ")",
                "„" + suggestion.entry().text() + "“ – Das System löst keine Maßnahme aus; es wird nur Ihre "
                        + "Entscheidung festgehalten und protokolliert.",
                textLabel, !adopt, label, (role, text) -> {
                    if (adopt) {
                        service.adopt(projectId, week, code, role, text);
                    } else {
                        service.dismiss(projectId, week, code, role, text);
                    }
                }, () -> {
                    Notification.show("Maßnahme " + code + ": " + label + " gespeichert", 3000,
                            Notification.Position.BOTTOM_START);
                    onChange.run();
                }).open();
    }

    /** Maßnahmentext, darunter klein die Quellenangabe des Katalogs (falls vorhanden). */
    private static Component measureCell(MeasureCatalogEntry entry) {
        Div cell = new Div(new Span(entry.text()));
        if (entry.source() != null) {
            Div source = new Div(sourceText(entry));
            source.addClassName("measure-source");
            cell.add(source);
        }
        return cell;
    }

    /** z. B. „Quelle: PMI (2025, S. 196 f.)“. */
    static String sourceText(MeasureCatalogEntry entry) {
        return "Quelle: " + entry.source();
    }

    private static Span strategyChip(MeasureStrategy strategy) {
        Span chip = new Span(strategy.getLabel());
        chip.addClassNames("level-chip", "level-none");
        return chip;
    }

    /** z. B. „übernommen · PMO · 25.11.2026 14:03 – Kommentar“. */
    static String statusText(MeasureDecision decision) {
        return decision.getDecision().getLabel() + " · " + decision.getRole().getLabel() + " · "
                + TIMESTAMP.format(decision.getDecidedAt())
                + (decision.getReason() == null ? "" : " – " + decision.getReason());
    }
}
