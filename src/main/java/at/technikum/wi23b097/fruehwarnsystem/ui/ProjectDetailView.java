package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.alert.AlertService;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.Assessment;
import at.technikum.wi23b097.fruehwarnsystem.measure.MeasureService;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.AiForecast;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.FactorRow;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.IndicatorRow;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailCalculator.RegisterComparison;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailService;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.ProjectDetailService.ProjectDetail;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ScoreFormat;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.FlexLayout;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Projektdetailansicht: Stand eines Projekts in einer Woche mit Score-Verlauf, Erklärung, Indikatoren, Datenstand,
 * Alerts und Abgleich mit dem Risikoregister.
 * <p>
 * Umsetzung FA-13, FA-05 (Verlauf, Trend), FA-08/FA-10 (Erklärung mit höchstens 5 Faktoren, alle Faktoren auf
 * Wunsch), FA-17 (teilw.), FA-21 (Datenstand, ersetzte und fehlende Werte), TA-03, TA-04 und TA-05. Die Logik
 * liegt in {@link ProjectDetailService}. Die Woche wird wie im Portfolio über {@code ?woche=…} gewählt. Die Alerts
 * des Projekts bieten dieselben Aktionen wie die Alert-Ansicht ({@link AlertActions}, FA-16). Oben steht die Karte
 * „KI-Prognose“; Ergebnisse des KI-Modells sind gekennzeichnet und verweisen auf „So arbeitet die KI“ (TA-04).
 * Direkt darunter stehen die Maßnahmenvorschläge mit „Übernehmen“ und „Verwerfen“ ({@link MeasurePanel}, FA-16).
 */
@Route(value = "projekt/:projectId", layout = MainLayout.class)
@PageTitle("Projekt – Frühwarnsystem")
public class ProjectDetailView extends VerticalLayout implements BeforeEnterObserver {

    public static final String PROJECT_ID = "projectId";

    private static final Locale GERMAN = Locale.GERMANY;
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", GERMAN).withZone(ZoneId.systemDefault());

    private final ProjectDetailService service;
    private final AlertService alertService;
    private final MeasureService measureService;
    private String projectId;
    private Integer week;

    public ProjectDetailView(ProjectDetailService service, AlertService alertService, MeasureService measureService) {
        this.service = service;
        this.alertService = alertService;
        this.measureService = measureService;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        projectId = event.getRouteParameters().get(PROJECT_ID).orElse("");
        week = event.getLocation().getQueryParameters().getSingleParameter(PortfolioView.WEEK_PARAMETER)
                .filter(value -> value.matches("\\d+")).map(Integer::valueOf).orElse(null);
        refresh();
    }

    /** Lädt die Ansicht neu, z. B. nach einer Aktion auf einen Alert. */
    private void refresh() {
        removeAll();
        Optional<ProjectDetail> detail = service.load(projectId, week);
        if (detail.isEmpty()) {
            add(backLink(week), new H2("Projekt " + projectId),
                    new Paragraph("Zu diesem Projekt gibt es (noch) keine Bewertung."));
            return;
        }
        show(detail.get());
    }

    private void show(ProjectDetail detail) {
        Assessment assessment = detail.assessment();
        add(backLink(detail.week()), new H2(detail.project().getName()), header(detail), aiForecastCard(detail),
                new MeasurePanel(measureService, detail.project().getId(), detail.week(),
                        detail.calendar().label(detail.week()), detail.measures(), this::refresh),
                register(detail.register(), detail.calendar().label(detail.week())));

        add(aiHeading("Risikoverlauf"));
        ChartJsCanvas history = new ChartJsCanvas("320px", "Verlauf des Risikowerts von " + detail.project().getName());
        history.setConfig(detail.historyChart());
        add(history, new Paragraph("Gestrichelte Linien: Schwellen Gelb und Rot. Dreieck: Alert (Wechsel in eine "
                + "höhere Stufe). Raute: Trend-Kennzeichen (anhaltende Verschlechterung). Graue Stufenlinie: "
                + "Einschätzung im Risikoregister (niedrig = 20, mittel = 55, hoch = 85; Lücke = nicht gepflegt) – "
                + "nur zur Orientierung, kein Risikowert."));

        add(aiHeading("Erklärung"));
        ChartJsCanvas factors = new ChartJsCanvas("380px", "Risikopunkte der wichtigsten Einflussfaktoren");
        factors.setConfig(detail.factorChart());
        Div text = new Div();
        detail.explanation().lines().forEach(line -> text.add(new Paragraph(line)));
        text.getStyle().set("flex", "1 1 28em");
        factors.getStyle().set("flex", "1 1 28em");
        FlexLayout explanation = new FlexLayout(text, factors);
        explanation.setFlexWrap(FlexLayout.FlexWrap.WRAP);
        explanation.setWidthFull();
        explanation.getStyle().set("gap", "var(--lumo-space-l)");
        Details allFactors = new Details("Alle Faktoren anzeigen", factorGrid(detail));
        allFactors.setWidthFull();
        add(explanation, allFactors);

        add(new H3("Indikatoren"), indicatorGrid(detail));
        add(new H3("Datenstand"), dataStand(detail, assessment));
        add(new H3("Alerts"), alertGrid(detail));
    }

    private RouterLink backLink(Integer week) {
        RouterLink link = new RouterLink("← Zurück zum Portfolio", PortfolioView.class);
        if (week != null) {
            link.setQueryParameters(QueryParameters.of(PortfolioView.WEEK_PARAMETER, String.valueOf(week)));
        }
        return link;
    }

    private Component header(ProjectDetail detail) {
        Assessment assessment = detail.assessment();
        Select<Integer> weekSelect = new Select<>();
        weekSelect.setLabel("Stand");
        weekSelect.setWidth("16rem");
        weekSelect.setItems(detail.weeks());
        weekSelect.setItemLabelGenerator(week -> detail.calendar().label(week) + " (Woche " + week + ")");
        weekSelect.setValue(detail.week());
        weekSelect.addValueChangeListener(event -> UI.getCurrent().navigate(ProjectDetailView.class,
                new RouteParameters(PROJECT_ID, detail.project().getId()),
                QueryParameters.of(PortfolioView.WEEK_PARAMETER, String.valueOf(event.getValue()))));

        Span level = new Span(assessment.getLevel().getLabel());
        level.addClassNames("level-chip", PortfolioView.levelClass(assessment.getLevel()));
        Span score = new Span("Risikowert " + ScoreFormat.text(assessment.getScore()) + " von 100");
        score.addClassName("kpi-value");
        HorizontalLayout status = new HorizontalLayout(level, score, AiLabels.badge(AiLabels.COMPUTED_BY_AI));
        status.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        if (assessment.isTrend()) {
            status.add(new Span("▲ Trend: Risikowert steigt seit mehreren Wochen deutlich"));
        }

        VerticalLayout header = new VerticalLayout(weekSelect,
                new Span(String.format("Kunde: %s · Projektwoche %d von %d · %s", orDash(detail.project().getClient()),
                        detail.projectWeek(), detail.plannedWeeks(), detail.calendar().label(detail.week()))),
                status);
        header.setPadding(false);
        if (detail.dataQualityReason() != null) {
            header.add(notice("⚠ Datenqualitätswarnung: " + detail.dataQualityReason(), "hint-icon-error"));
        }
        if (detail.uncertaintyReason() != null) {
            header.add(notice("? Bewertung unsicher – " + detail.uncertaintyReason(), null));
        }
        Span versions = new Span(String.format("Modellversion %d · Konfigurationsversion %d · Ampelverfahren: %s",
                assessment.getModelVersionId(), assessment.getConfigVersionId(),
                assessment.getReferenceLevel().getLabel()));
        versions.getStyle().set("color", "var(--lumo-secondary-text-color)").set("font-size", "var(--lumo-font-size-s)");
        header.add(versions);
        return header;
    }

    /** Karte „KI-Prognose“: Prognosestufe, stärkste Treiber und gegebenenfalls die Trendfortschreibung. */
    private static Component aiForecastCard(ProjectDetail detail) {
        AiForecast forecast = detail.forecast();
        Span title = AiLabels.badge("KI-Prognose");
        title.addClassName("ai-card-title");
        Span level = new Span(forecast.sentence());
        level.addClassNames("level-chip", "ai-card-level", AiLabels.forecastClass(forecast.level()));

        Div card = new Div(title, level);
        card.addClassName("ai-card");
        card.add(new Paragraph(forecast.drivers().isEmpty()
                ? "Stärkste Treiber: In dieser Woche erhöht kein Faktor das Risiko."
                : "Stärkste Treiber: " + String.join(", ", forecast.drivers().stream()
                .map(driver -> String.format(GERMAN, "%s (%+.1f Punkte)", driver.label(), driver.points()))
                .toList())));
        if (forecast.weeksToRed() != null) {
            Icon trendIcon = VaadinIcon.TRENDING_UP.create();
            trendIcon.addClassName("hint-icon");
            int weeks = forecast.weeksToRed();
            Span text = new Span(String.format("Einfache Trendfortschreibung (keine KI): Bei gleichbleibendem Trend Rot "
                    + "in ca. %d %s.", weeks, weeks == 1 ? "Woche" : "Wochen"));
            HorizontalLayout trend = new HorizontalLayout(trendIcon, text);
            trend.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
            trend.setSpacing(false);
            trend.getStyle().set("gap", "var(--lumo-space-xs)");
            card.add(trend);
        }
        Span footnote = new Span(detail.modelInfo().forecastFootnote() + " ");
        RouterLink howItWorks = new RouterLink("So arbeitet die KI", AiModelView.class);
        Div small = new Div(footnote, howItWorks);
        small.addClassName("secondary-text");
        card.add(small);
        return card;
    }

    /** Abschnittsüberschrift mit dem Hinweis „vom KI-Modell berechnet“. */
    private static Component aiHeading(String text) {
        HorizontalLayout heading = new HorizontalLayout(new H3(text), AiLabels.badge(AiLabels.COMPUTED_BY_AI));
        heading.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        return heading;
    }

    private static Component register(RegisterComparison register, String weekLabel) {
        Div box = new Div();
        box.addClassName("kpi");
        if (register.manual() == null) {
            box.add(new Span("Abgleich Risikoregister (" + weekLabel + "): nicht gepflegt – in dieser Woche gibt es "
                    + "keine manuelle Einschätzung. Systemstufe „" + register.system().getLabel() + "“."));
            return box;
        }
        box.add(new Span(String.format("Abgleich Risikoregister (%s): manuelle Einschätzung „%s“, Systemstufe „%s“",
                weekLabel, register.manual().getLabel(), register.system().getLabel())));
        if (register.deviates()) {
            Span deviation = new Span(" – deutliche Abweichung (" + register.levelDistance()
                    + " Stufen), bitte prüfen");
            deviation.addClassName("role-overloaded");
            box.add(deviation);
            box.addClassName("register-deviation");
        }
        return box;
    }

    private static Grid<FactorRow> factorGrid(ProjectDetail detail) {
        Grid<FactorRow> grid = new Grid<>();
        grid.addColumn(FactorRow::label).setHeader("Einflussfaktor").setWidth("14rem").setFlexGrow(0);
        grid.addColumn(FactorRow::valueText).setHeader("Rohwert").setAutoWidth(true);
        grid.addColumn(FactorRow::direction).setHeader("Richtung").setAutoWidth(true);
        grid.addColumn(row -> row.assessable() ? String.format(GERMAN, "%+.1f", row.points()) : "–")
                .setHeader("Risikopunkte").setAutoWidth(true);
        grid.addColumn(row -> row.assessable() ? String.format(GERMAN, "%+.3f", row.contribution()) : "0")
                .setHeader("Beitrag (Logit)").setAutoWidth(true);
        grid.addColumn(FactorRow::status).setHeader("Status").setAutoWidth(true);
        grid.addColumn(FactorRow::notes).setHeader("Hinweise").setFlexGrow(3);
        grid.setItems(detail.allFactors());
        grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT, GridVariant.LUMO_COMPACT);
        grid.setAllRowsVisible(true);
        return grid;
    }

    private static Grid<IndicatorRow> indicatorGrid(ProjectDetail detail) {
        Grid<IndicatorRow> grid = new Grid<>();
        grid.addColumn(IndicatorRow::name).setHeader("Indikator").setWidth("11rem").setFlexGrow(0);
        grid.addColumn(IndicatorRow::riskLabel).setHeader("Warnsignal").setWidth("12rem").setFlexGrow(0);
        grid.addColumn(IndicatorRow::valueText).setHeader("Rohwert").setWidth("17rem").setFlexGrow(0);
        grid.addColumn(IndicatorRow::status).setHeader("Status").setWidth("10rem").setFlexGrow(0);
        grid.addColumn(IndicatorRow::notes).setHeader("Hinweis").setFlexGrow(1);
        grid.setItems(detail.indicators());
        grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT, GridVariant.LUMO_COMPACT);
        grid.setAllRowsVisible(true);
        return grid;
    }

    private static Component dataStand(ProjectDetail detail, Assessment assessment) {
        VerticalLayout layout = new VerticalLayout(new Span(String.format("Importiert %s · Quelle: %s",
                TIMESTAMP.format(assessment.getImportedAt()), assessment.getDataSource())));
        layout.setPadding(false);
        if (detail.qualityFlags().isEmpty()) {
            layout.add(new Span("Alle Werte dieser Woche sind Originalwerte (keine ersetzten oder fehlenden Werte)."));
        } else {
            layout.add(new Span("Ersetzte und fehlende Werte dieser Woche:"));
            UnorderedList list = new UnorderedList();
            detail.qualityFlags().forEach(flag -> list.add(new ListItem(flag)));
            layout.add(list);
        }
        return layout;
    }

    private Component alertGrid(ProjectDetail detail) {
        if (detail.alerts().isEmpty()) {
            return new Span("Bis zu dieser Woche gibt es keine Alerts.");
        }
        Grid<Alert> grid = new Grid<>();
        grid.addColumn(alert -> detail.calendar().label(alert.getWeek()) + " (Woche " + alert.getWeek() + ")")
                .setHeader("Woche").setAutoWidth(true);
        grid.addComponentColumn(alert -> {
            Span chip = new Span(alert.getLevel().getLabel());
            chip.addClassNames("level-chip", PortfolioView.levelClass(alert.getLevel()));
            return chip;
        }).setHeader("Stufe").setAutoWidth(true);
        grid.addColumn(alert -> alert.getPreviousLevel() == null ? "keine Bewertung"
                : alert.getPreviousLevel().getLabel()).setHeader("Vorher").setAutoWidth(true);
        grid.addColumn(alert -> ScoreFormat.text(alert.getScore())).setHeader("Risikowert").setAutoWidth(true);
        grid.addColumn(alert -> alert.getStatus().getLabel()
                + (alert.getDecidedByRole() == null ? "" : " (" + alert.getDecidedByRole().getLabel() + ")")
                + (alert.getDecisionReason() == null ? "" : " – " + alert.getDecisionReason())).setHeader("Status")
                .setFlexGrow(2);
        grid.addColumn(alert -> String.join(", ", Stream.of(
                        alert.isUncertain() ? "unsicher" : null,
                        alert.getOrigin() == Alert.Origin.CONFIG_CHANGE ? alert.getOrigin().getLabel() : null)
                .filter(Objects::nonNull).toList())).setHeader("Hinweis").setAutoWidth(true);
        grid.addComponentColumn(alert -> new AlertActions(alertService, alert.getId(), alert.getStatus(),
                        detail.project().getId() + ", " + detail.calendar().label(alert.getWeek()) + ", "
                                + alert.getLevel().getLabel(), this::refresh))
                .setHeader("Aktionen").setWidth("19rem").setFlexGrow(0);
        grid.setItems(detail.alerts().reversed());
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_WRAP_CELL_CONTENT);
        grid.setAllRowsVisible(true);
        return grid;
    }

    private static Component notice(String text, String className) {
        Span notice = new Span(text);
        notice.addClassName("notice");
        if (className != null) {
            notice.addClassName(className);
        }
        return notice;
    }

    private static String orDash(String value) {
        return value == null ? "–" : value;
    }
}
