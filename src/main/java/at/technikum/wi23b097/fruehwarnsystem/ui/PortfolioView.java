package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.domain.ReferenceLevel;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.PortfolioFilter;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.PortfolioService;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.PortfolioService.PortfolioOverview;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectRow;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.RoleLoadRow;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ScoreFormat;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.shared.Tooltip;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Portfolio-Übersicht: alle laufenden Projekte einer Woche mit Warnstufe, Risikowert, Trend, Haupttreiber und
 * offenen Alerts sowie die Auslastung der gemeinsam genutzten Rollen.
 * <p>
 * Umsetzung FA-12 (sortier- und filterbar), FA-14 (teilw., Rollenengpässe mit betroffenen Projekten), FA-05
 * (Trend), FA-10 (Haupttreiber), FA-21 (Datenstand), TA-03 (Unsicherheit und Datenqualitätswarnung mit Grund),
 * TA-05 (Modell-/Konfigurationsversion), TA-07 und TA-04 (Spalte „KI-Warnstufe (Prognose 4 Wochen)“, Kennzeichnung
 * der Ergebnisse des KI-Modells, Verweis auf „So arbeitet die KI“). Die Logik liegt in {@link PortfolioService}. Die Woche kann
 * über die Auswahl „Stand“ oder den URL-Parameter {@value #WEEK_PARAMETER} gewählt werden.
 */
@Route(value = "", layout = MainLayout.class)
@PageTitle("Portfolio – Frühwarnsystem")
public class PortfolioView extends VerticalLayout implements BeforeEnterObserver {

    /** URL-Parameter für die gewählte Datensatzwoche, z. B. {@code /?woche=5} (für Lesezeichen und Screenshots). */
    public static final String WEEK_PARAMETER = "woche";

    private static final Locale GERMAN = Locale.GERMANY;
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", GERMAN).withZone(ZoneId.systemDefault());

    private final PortfolioService service;

    private final Select<Integer> weekSelect = new Select<>();
    private final HorizontalLayout kpis = new HorizontalLayout();
    private final Paragraph versionInfo = new Paragraph();
    private final CheckboxGroup<WarningLevel> levelFilter = new CheckboxGroup<>("Warnstufe");
    private final Checkbox onlyOpenAlerts = new Checkbox("nur mit offenen Alerts");
    private final Checkbox onlyTrend = new Checkbox("nur mit Trend");
    private final TextField search = new TextField("Projekt suchen");
    private final Checkbox showReference = new Checkbox("Spalte „Referenzverfahren (Ampel)“ einblenden");
    private final Span roleFilterInfo = new Span();
    private final Button clearRoleFilter = new Button("Rollenfilter aufheben");
    private final Grid<ProjectRow> grid = new Grid<>();
    private final Grid<RoleLoadRow> roleGrid = new Grid<>();
    private Grid.Column<ProjectRow> referenceColumn;
    private Grid.Column<ProjectRow> levelColumn;

    private PortfolioOverview overview;
    private RoleLoadRow selectedRole;
    private boolean updatingWeek;

    public PortfolioView(PortfolioService service) {
        this.service = service;
        setSizeFull();
        add(new H2("Portfolio"));

        Optional<PortfolioOverview> initial = service.load(null);
        if (initial.isEmpty()) {
            add(new Paragraph("Es liegen noch keine Bewertungen vor. Bitte Daten importieren (siehe Startparameter)."));
            return;
        }
        add(buildHeader(), kpis, versionInfo, aiNote(), buildFilters(), grid, new H3("Rollenengpässe"),
                new Paragraph("Auslastung = Bedarf aller Projekte / verfügbare Stunden der Rolle in der gewählten "
                        + "Woche. Klick auf eine Rolle zeigt nur deren Projekte."), roleGrid);
        configureProjectGrid();
        configureRoleGrid();
        show(initial.get());
    }

    private Component buildHeader() {
        weekSelect.setLabel("Stand");
        weekSelect.setWidth("16rem");
        weekSelect.addValueChangeListener(event -> {
            if (!updatingWeek && event.getValue() != null) {
                service.load(event.getValue()).ifPresent(this::show);
            }
        });
        HorizontalLayout header = new HorizontalLayout(weekSelect);
        header.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.END);
        return header;
    }

    private Component buildFilters() {
        levelFilter.setItems(WarningLevel.values());
        levelFilter.setItemLabelGenerator(WarningLevel::getLabel);
        levelFilter.addValueChangeListener(event -> applyFilter());
        onlyOpenAlerts.addValueChangeListener(event -> applyFilter());
        onlyTrend.addValueChangeListener(event -> applyFilter());
        search.setPlaceholder("Name, Nummer oder Kunde");
        search.setWidth("18rem");
        search.setClearButtonVisible(true);
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(event -> applyFilter());
        showReference.addValueChangeListener(event -> referenceColumn.setVisible(event.getValue()));
        clearRoleFilter.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        clearRoleFilter.addClickListener(event -> {
            selectedRole = null;
            applyFilter();
        });

        HorizontalLayout checkboxes = new HorizontalLayout(onlyOpenAlerts, onlyTrend, showReference);
        HorizontalLayout roleInfo = new HorizontalLayout(roleFilterInfo, clearRoleFilter);
        roleInfo.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        HorizontalLayout filters = new HorizontalLayout(levelFilter, search);
        filters.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.END);
        filters.setWrap(true);
        VerticalLayout layout = new VerticalLayout(filters, checkboxes, roleInfo);
        layout.setPadding(false);
        layout.setSpacing(false);
        return layout;
    }

    private void configureProjectGrid() {
        grid.addColumn(PortfolioView::projectLabel).setHeader("Projekt")
                .setComparator(Comparator.comparing(ProjectRow::name)).setWidth("9rem").setFlexGrow(1);
        grid.addColumn(row -> row.client() == null ? "–" : row.client()).setHeader("Kunde")
                .setComparator(Comparator.comparing(row -> row.client() == null ? "" : row.client()))
                .setWidth("7.5rem").setFlexGrow(0);
        levelColumn = grid.addColumn(new ComponentRenderer<>(row -> levelChip(row.level())))
                .setComparator(Comparator.comparing(ProjectRow::level)).setAutoWidth(true);
        grid.addColumn(new ComponentRenderer<>(this::hintCell)).setHeader("Hinweise")
                .setComparator(Comparator.comparing(row -> (row.dataQualityWarning() ? 2 : 0) + (row.uncertain() ? 1 : 0)))
                .setAutoWidth(true).setFlexGrow(0);
        Grid.Column<ProjectRow> scoreColumn = grid.addColumn(row -> ScoreFormat.text(row.score()))
                .setHeader(AiLabels.header("Risikowert")).setComparator(Comparator.comparingDouble(ProjectRow::score))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(new ComponentRenderer<>(this::trendCell)).setHeader("Trend")
                .setComparator(Comparator.comparing(ProjectRow::trend)).setAutoWidth(true);
        grid.addColumn(this::driverText).setHeader(AiLabels.header("Haupttreiber"))
                .setComparator(Comparator.comparing(row -> row.mainDriver() == null ? "" : row.mainDriver()))
                .setWidth("12rem").setFlexGrow(2);
        grid.addColumn(ProjectRow::openAlerts).setHeader("Offene Alerts")
                .setComparator(Comparator.comparingInt(ProjectRow::openAlerts)).setWidth("7rem").setFlexGrow(0);
        grid.addColumn(row -> row.projectWeek() + " von " + row.plannedWeeks()).setHeader("Projektwoche")
                .setComparator(Comparator.comparingInt(ProjectRow::projectWeek)).setAutoWidth(true).setFlexGrow(0);
        referenceColumn = grid.addColumn(row -> referenceText(row.reference()))
                .setHeader("Referenzverfahren (Ampel)").setComparator(Comparator.comparing(ProjectRow::reference))
                .setAutoWidth(true);
        referenceColumn.setVisible(false);
        grid.sort(GridSortOrder.desc(scoreColumn).build());
        grid.setMultiSort(false);
        grid.addItemClickListener(event -> UI.getCurrent().navigate(ProjectDetailView.class,
                new RouteParameters(ProjectDetailView.PROJECT_ID, event.getItem().projectId()),
                QueryParameters.of(WEEK_PARAMETER, String.valueOf(overview.week()))));
        grid.setTooltipGenerator(row -> "Details zu " + row.name() + " öffnen");
        grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT, GridVariant.LUMO_ROW_STRIPES);
        grid.setAllRowsVisible(true);
    }

    private void configureRoleGrid() {
        roleGrid.addColumn(row -> row.role().getLabel()).setHeader("Rolle").setAutoWidth(true);
        roleGrid.addColumn(new ComponentRenderer<>(row -> {
            Span load = new Span(row.load() == null ? "unbekannt" : String.format(GERMAN, "%.0f %%", 100 * row.load()));
            if (row.overloaded()) {
                load.setText(load.getText() + " – überlastet");
                load.addClassName("role-overloaded");
            }
            return load;
        })).setHeader("Auslastung").setAutoWidth(true);
        roleGrid.addColumn(row -> hours(row.demand())).setHeader("Bedarf").setAutoWidth(true);
        roleGrid.addColumn(row -> hours(row.capacity())).setHeader("Kapazität").setAutoWidth(true);
        roleGrid.addColumn(row -> row.projectIds().size() + (row.projectIds().isEmpty() ? "" : ": "
                + String.join(", ", row.projectIds()))).setHeader("Projekte mit Bedarf").setFlexGrow(3);
        roleGrid.addColumn(new ComponentRenderer<>(row -> row.notes().isEmpty() ? new Span()
                : hintIcon(VaadinIcon.INFO_CIRCLE, "Hinweis zu den Daten: " + String.join("; ", row.notes()), false)))
                .setHeader("Hinweise").setAutoWidth(true);
        roleGrid.setPartNameGenerator(row -> row.overloaded() ? "overloaded" : null);
        roleGrid.addItemClickListener(event -> {
            selectedRole = event.getItem();
            applyFilter();
        });
        roleGrid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT);
        roleGrid.setAllRowsVisible(true);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (overview == null) {
            return;
        }
        event.getLocation().getQueryParameters().getSingleParameter(WEEK_PARAMETER)
                .filter(value -> value.matches("\\d+"))
                .flatMap(value -> service.load(Integer.valueOf(value)))
                .ifPresent(this::show);
    }

    /** Zeigt den Stand einer Woche an. */
    private void show(PortfolioOverview newOverview) {
        overview = newOverview;
        updatingWeek = true;
        weekSelect.setItems(overview.weeks());
        weekSelect.setItemLabelGenerator(week -> overview.calendar().label(week) + " (Woche " + week + ")");
        weekSelect.setValue(overview.week());
        updatingWeek = false;

        kpis.removeAll();
        for (WarningLevel level : WarningLevel.values()) {
            kpis.add(kpi(level.getLabel(), overview.levelCounts().get(level), levelClass(level)));
        }
        // Nur Projekte mit Daten in dieser Woche; die Navigation zählt alle offenen Alerts
        Component openAlerts = kpi("offene Alerts in dieser Woche", overview.openAlerts(), null);
        Tooltip.forComponent(openAlerts).withText("Alerts von Projekten, die in der gewählten Woche Daten haben; "
                + "insgesamt offen: " + overview.totalOpenAlerts());
        kpis.add(openAlerts);
        kpis.setWrap(true);
        versionInfo.setText(String.format("Stand %s · Datenstand: importiert %s aus %s · Modellversion %d · "
                        + "Konfigurationsversion %d", overview.calendar().label(overview.week()),
                TIMESTAMP.format(overview.importedAt()), overview.dataSource(), overview.modelVersionId(),
                overview.configVersionId()));
        // Horizont aus der Modellversion (Zielgröße des Trainings)
        int horizon = overview.horizonWeeks();
        levelColumn.setHeader(AiLabels.header("KI-Warnstufe (Prognose " + horizon + " Wochen)",
                "Vom KI-Modell vorhergesagt: Wird das Projekt in den nächsten " + horizon + " Wochen kritisch?"));
        roleGrid.setItems(overview.roleLoads());
        selectedRole = selectedRole == null ? null : overview.roleLoads().stream()
                .filter(row -> row.role() == selectedRole.role()).findFirst().orElse(null);
        applyFilter();
    }

    private void applyFilter() {
        PortfolioFilter filter = new PortfolioFilter(new HashSet<>(levelFilter.getValue()), onlyOpenAlerts.getValue(),
                onlyTrend.getValue(), search.getValue(), selectedRole == null ? null : selectedRole.role(),
                selectedRole == null ? Set.of() : new HashSet<>(selectedRole.projectIds()));
        List<ProjectRow> rows = filter.apply(overview.rows());
        grid.setItems(rows);
        roleFilterInfo.setText(selectedRole == null ? "" : "Gefiltert auf Projekte mit Bedarf an "
                + selectedRole.role().getLabel() + " (" + selectedRole.projectIds().size() + ")");
        clearRoleFilter.setVisible(selectedRole != null);
    }

    /** Hinweis, welche Spalten das KI-Modell berechnet, mit Verweis auf „So arbeitet die KI“. */
    private static Component aiNote() {
        Span text = new Span("KI-Warnstufe, Risikowert und Haupttreiber sind " + AiLabels.COMPUTED_BY_AI
                + " (Symbol in der Spaltenüberschrift).");
        // Anchor statt RouterLink: braucht beim Aufbau der Ansicht keinen Router; router-link navigiert ohne Neuladen
        Anchor link = new Anchor(AiModelView.ROUTE, "So arbeitet die KI");
        link.getElement().setAttribute("router-link", true);
        HorizontalLayout note = new HorizontalLayout(AiLabels.badge("KI"), text, link);
        note.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        note.setWrap(true);
        note.addClassName("ai-note");
        return note;
    }

    /** Projektname; die Nummer wird nur ergänzt, wenn sie nicht schon im Namen steht. */
    private static String projectLabel(ProjectRow row) {
        return row.name().contains(row.projectId()) ? row.name() : row.name() + " (" + row.projectId() + ")";
    }

    private static Component kpi(String label, long value, String levelClass) {
        Span number = new Span(String.valueOf(value));
        number.addClassName("kpi-value");
        Span text = new Span(label);
        if (levelClass != null) {
            text.addClassNames("level-chip", levelClass);
        }
        Div box = new Div(number, new Span(" "), text);
        box.addClassName("kpi");
        return box;
    }

    private static Span levelChip(WarningLevel level) {
        Span chip = new Span(level.getLabel());
        chip.addClassNames("level-chip", levelClass(level));
        return chip;
    }

    /** CSS-Klasse des Stufen-Chips (Farbe ergänzt den Text, ersetzt ihn nicht). */
    static String levelClass(WarningLevel level) {
        return switch (level) {
            case GREEN -> "level-green";
            case YELLOW -> "level-yellow";
            case RED -> "level-red";
        };
    }

    private Component trendCell(ProjectRow row) {
        if (!row.trend()) {
            return new Span("–");
        }
        Span trend = new Span("▲ steigt");
        Tooltip.forComponent(trend).withText("Risikowert ist mehrere Wochen in Folge deutlich gestiegen "
                + "(Trend-Kennzeichen)");
        return trend;
    }

    private String driverText(ProjectRow row) {
        if (row.mainDriver() == null) {
            return "–";
        }
        return String.format(GERMAN, "%s (%+.1f Punkte)", row.mainDriver(), row.mainDriverPoints());
    }

    private Component hintCell(ProjectRow row) {
        HorizontalLayout hints = new HorizontalLayout();
        hints.setSpacing(false);
        if (row.dataQualityWarning()) {
            hints.add(hintIcon(VaadinIcon.WARNING, "Datenqualitätswarnung – " + row.dataQualityReason(), true));
        }
        if (row.uncertain()) {
            hints.add(hintIcon(VaadinIcon.QUESTION_CIRCLE, "Bewertung unsicher. " + row.uncertaintyReason(), false));
        }
        if (hints.getComponentCount() == 0) {
            hints.add(new Span("–"));
        }
        return hints;
    }

    private static Component hintIcon(VaadinIcon symbol, String text, boolean error) {
        Icon icon = symbol.create();
        icon.addClassName("hint-icon");
        if (error) {
            icon.addClassName("hint-icon-error");
        }
        icon.getElement().setAttribute("aria-label", text);
        Span wrapper = new Span(icon);
        Tooltip.forComponent(wrapper).withText(text);
        return wrapper;
    }

    private static String referenceText(ReferenceLevel level) {
        return level == null ? "–" : level.getLabel();
    }

    private static String hours(Double value) {
        return value == null ? "unbekannt" : String.format(GERMAN, "%.0f h", value);
    }
}
