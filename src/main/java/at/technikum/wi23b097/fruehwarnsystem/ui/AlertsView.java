package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.alert.AlertFilter;
import at.technikum.wi23b097.fruehwarnsystem.alert.AlertRow;
import at.technikum.wi23b097.fruehwarnsystem.alert.AlertService;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertEvent;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ScoreFormat;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Ansicht „Alerts“: alle Alerts mit Filter und Aktionen.
 * <p>
 * Umsetzung FA-16 (bestätigen, verwerfen mit Begründung, wieder öffnen, kommentieren; keine automatischen
 * Maßnahmen), TA-06 (Verlauf je Alert), TA-10 (Rolle statt Name) und TA-04 (Risikowert als Ergebnis des KI-Modells
 * gekennzeichnet). Standard: offene Alerts, neueste zuerst.
 */
@Route(value = "alerts", layout = MainLayout.class)
@PageTitle("Alerts – Frühwarnsystem")
public class AlertsView extends VerticalLayout {

    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.GERMANY).withZone(ZoneId.systemDefault());

    private final AlertService service;
    private final CheckboxGroup<Alert.Status> statusFilter = new CheckboxGroup<>("Status");
    private final CheckboxGroup<WarningLevel> levelFilter = new CheckboxGroup<>("Stufe");
    private final ComboBox<String> projectFilter = new ComboBox<>("Projekt");
    private final ComboBox<Integer> weekFilter = new ComboBox<>("Woche");
    private final Grid<AlertRow> grid = new Grid<>();
    private final Span count = new Span();

    public AlertsView(AlertService service) {
        this.service = service;
        add(new H2("Alerts"), new Paragraph("Alerts entstehen beim Wechsel eines Projekts in eine höhere Warnstufe. "
                + "Sie können bestätigt, mit Begründung verworfen, wieder geöffnet und kommentiert werden. "
                + "Das System löst dabei keine Maßnahmen aus – es hält nur die Entscheidung fest und protokolliert sie "
                + "im Audit-Log. Gespeichert wird nur die Rolle, kein Name."));
        add(filters(), count, grid);
        configureGrid();
        refresh();
    }

    private Component filters() {
        statusFilter.setItems(Alert.Status.values());
        statusFilter.setItemLabelGenerator(Alert.Status::getLabel);
        statusFilter.setValue(Set.of(Alert.Status.OPEN));
        statusFilter.addValueChangeListener(event -> refresh());
        levelFilter.setItems(WarningLevel.YELLOW, WarningLevel.RED);
        levelFilter.setItemLabelGenerator(WarningLevel::getLabel);
        levelFilter.addValueChangeListener(event -> refresh());
        Map<String, String> projects = service.projectsWithAlerts();
        projectFilter.setItems(projects.keySet());
        projectFilter.setItemLabelGenerator(id -> projects.get(id).contains(id) ? projects.get(id)
                : projects.get(id) + " (" + id + ")");
        projectFilter.setClearButtonVisible(true);
        projectFilter.setPlaceholder("alle");
        projectFilter.setWidth("16rem");
        projectFilter.addValueChangeListener(event -> refresh());
        List<AlertRow> all = service.list(new AlertFilter(Set.of(), Set.of(), null, null));
        Map<Integer, String> weeks = new TreeMap<>(Comparator.reverseOrder());
        all.forEach(row -> weeks.put(row.week(), row.weekLabel() + " (Woche " + row.week() + ")"));
        weekFilter.setItems(weeks.keySet());
        weekFilter.setItemLabelGenerator(weeks::get);
        weekFilter.setClearButtonVisible(true);
        weekFilter.setPlaceholder("alle");
        weekFilter.setWidth("14rem");
        weekFilter.addValueChangeListener(event -> refresh());

        HorizontalLayout filters = new HorizontalLayout(statusFilter, levelFilter, projectFilter, weekFilter);
        filters.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.END);
        filters.setWrap(true);
        return filters;
    }

    private void configureGrid() {
        grid.addColumn(row -> row.weekLabel() + " (Woche " + row.week() + ")").setHeader("Woche")
                .setWidth("8rem").setFlexGrow(0);
        grid.addColumn(new ComponentRenderer<>(row -> {
            RouterLink link = new RouterLink(row.projectName().contains(row.projectId()) ? row.projectName()
                    : row.projectName() + " (" + row.projectId() + ")", ProjectDetailView.class,
                    new RouteParameters(ProjectDetailView.PROJECT_ID, row.projectId()));
            link.setQueryParameters(QueryParameters.of(PortfolioView.WEEK_PARAMETER, String.valueOf(row.week())));
            return link;
        })).setHeader("Projekt").setWidth("10rem").setFlexGrow(1);
        grid.addColumn(new ComponentRenderer<>(row -> chip(row.level()))).setHeader("Stufe").setWidth("10rem")
                .setFlexGrow(0);
        grid.addColumn(row -> row.previousLevel() == null ? "keine Bewertung" : row.previousLevel().getLabel())
                .setHeader("Vorher").setWidth("8rem").setFlexGrow(0);
        grid.addColumn(row -> ScoreFormat.text(row.score()) + (row.uncertain() ? " (unsicher)" : "")
                        + (row.origin() == Alert.Origin.CONFIG_CHANGE ? " · " + row.origin().getLabel() : ""))
                .setHeader(AiLabels.header("Risikowert")).setWidth("7rem").setFlexGrow(0);
        grid.addColumn(this::statusText).setHeader("Status").setWidth("9rem").setFlexGrow(1);
        grid.addColumn(new ComponentRenderer<>(row -> new AlertActions(service, row.alertId(), row.status(),
                        row.projectId() + ", " + row.weekLabel() + ", " + row.level().getLabel(), this::refresh)))
                .setHeader("Aktionen").setWidth("17rem").setFlexGrow(0);
        grid.setItemDetailsRenderer(new ComponentRenderer<>(this::history));
        grid.setDetailsVisibleOnClick(true);
        grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT, GridVariant.LUMO_ROW_STRIPES);
        grid.setAllRowsVisible(true);
    }

    private void refresh() {
        AlertFilter filter = new AlertFilter(new HashSet<>(statusFilter.getValue()), new HashSet<>(levelFilter.getValue()),
                projectFilter.getValue(), weekFilter.getValue());
        List<AlertRow> rows = service.list(filter);
        grid.setItems(rows);
        count.setText(rows.size() + " Alerts · offen insgesamt: " + service.countOpen()
                + " · Klick auf eine Zeile zeigt den Verlauf");
    }

    private String statusText(AlertRow row) {
        StringBuilder text = new StringBuilder(row.status().getLabel());
        if (row.decidedByRole() != null) {
            text.append(" (").append(row.decidedByRole().getLabel());
            if (row.decidedAt() != null) {
                text.append(", ").append(TIMESTAMP.format(row.decidedAt()));
            }
            text.append(')');
        }
        if (row.decisionReason() != null) {
            text.append(": ").append(row.decisionReason());
        }
        long comments = row.events().stream().filter(event -> event.getType() == AlertEvent.Type.COMMENTED).count();
        if (comments > 0) {
            text.append(" · ").append(comments).append(comments == 1 ? " Kommentar" : " Kommentare");
        }
        return text.toString();
    }

    private Component history(AlertRow row) {
        Div history = new Div();
        if (row.events().isEmpty()) {
            history.add(new Span("Noch keine Entscheidungen oder Kommentare."));
            return history;
        }
        for (AlertEvent event : row.events()) {
            history.add(new Paragraph(TIMESTAMP.format(event.getTimestamp()) + " · " + event.getRole().getLabel()
                    + " · " + event.getType().getLabel() + (event.getText() == null ? "" : ": " + event.getText())));
        }
        return history;
    }

    static Span chip(WarningLevel level) {
        Span chip = new Span(level.getLabel());
        chip.addClassNames("level-chip", PortfolioView.levelClass(level));
        return chip;
    }
}
