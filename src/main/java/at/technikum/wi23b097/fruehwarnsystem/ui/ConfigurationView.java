package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.config.ConfigDraft;
import at.technikum.wi23b097.fruehwarnsystem.config.ConfigPreviewService;
import at.technikum.wi23b097.fruehwarnsystem.config.ConfigPreviewService.LevelChange;
import at.technikum.wi23b097.fruehwarnsystem.config.ConfigPreviewService.Preview;
import at.technikum.wi23b097.fruehwarnsystem.config.ConfigService;
import at.technikum.wi23b097.fruehwarnsystem.config.ConfigService.VersionRow;
import at.technikum.wi23b097.fruehwarnsystem.config.ConfigValidationException;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ModelTrainingService;
import at.technikum.wi23b097.fruehwarnsystem.scoring.ScoreFormat;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Ansicht „Konfiguration“: Schwellen, Trend-Regel und Gewichtsfaktoren bearbeiten, Auswirkung vorab ansehen,
 * mit Begründung speichern, frühere Versionen wiederherstellen.
 * <p>
 * Umsetzung FA-07 (ohne Programmänderung anpassbar), TA-05 (Versionierung, keine Version wird überschrieben),
 * TA-06/TA-10 (Audit-Eintrag mit Rolle) und Grundlage für H4. Das Modell selbst (Neutraining) wird hier nicht
 * geändert. Die Logik liegt in {@link ConfigService} und {@link ConfigPreviewService}. Der Risikowert der Vorschau ist
 * als Ergebnis des KI-Modells gekennzeichnet (TA-04).
 */
@Route(value = "konfiguration", layout = MainLayout.class)
@PageTitle("Konfiguration – Frühwarnsystem")
public class ConfigurationView extends VerticalLayout {

    private static final Locale GERMAN = Locale.GERMANY;
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", GERMAN).withZone(ZoneId.systemDefault());

    private final ConfigService configService;
    private final ConfigPreviewService previewService;
    private final Optional<ModelVersion> model;

    private final Paragraph currentInfo = new Paragraph();
    private final NumberField yellow = new NumberField("Gelb ab Risikowert");
    private final NumberField red = new NumberField("Rot ab Risikowert");
    private final IntegerField trendWeeks = new IntegerField("Trend: Anstiege in Folge (Wochen)");
    private final NumberField trendMinIncrease = new NumberField("Trend: Mindestanstieg (Punkte)");
    private final Map<IndicatorCode, NumberField> factors = new EnumMap<>(IndicatorCode.class);
    private final Div errors = new Div();
    private final VerticalLayout preview = new VerticalLayout();
    private final Grid<VersionRow> versions = new Grid<>();

    public ConfigurationView(ConfigService configService, ConfigPreviewService previewService,
                             ModelTrainingService modelService) {
        this.configService = configService;
        this.previewService = previewService;
        this.model = modelService.currentModel();

        add(new H2("Konfiguration"), new Paragraph("Hier lassen sich die Schwellen der Warnstufen, die Trend-Regel "
                + "und die Gewichte der Indikatoren fachlich anpassen. Jede gespeicherte Änderung erzeugt eine neue "
                + "Version (mit Rolle und Begründung) und bewertet alle Projekte neu; neue Alerts entstehen dabei nur "
                + "für die aktuellste Woche. Das gelernte Modell selbst wird hier nicht verändert."), currentInfo);
        add(new H3("Warnstufen und Trend"), thresholdFields(), new H3("Gewichtsfaktoren je Indikator"),
                new Paragraph("Wirksames Gewicht = Faktor × gelerntes Gewicht. Faktor 1,0 = gelerntes Gewicht, "
                        + "0 = Indikator ausschalten, 2,0 = doppelt gewichten."), factorFields());
        errors.addClassName("notice");
        errors.addClassName("hint-icon-error");
        errors.setVisible(false);
        add(errors, buttons(), preview, new H3("Versionen"), versions);
        preview.setPadding(false);
        configureVersions();
        loadCurrent();
    }

    private Component thresholdFields() {
        for (NumberField field : List.of(yellow, red)) {
            field.setMin(0);
            field.setMax(100);
            field.setStep(1);
            field.setStepButtonsVisible(true);
        }
        trendWeeks.setMin(1);
        trendWeeks.setMax(ConfigDraft.MAX_TREND_WEEKS);
        trendWeeks.setStepButtonsVisible(true);
        trendMinIncrease.setMin(0);
        trendMinIncrease.setMax(100);
        trendMinIncrease.setStep(1);
        trendMinIncrease.setStepButtonsVisible(true);
        trendWeeks.setWidth("17rem");
        trendMinIncrease.setWidth("17rem");
        HorizontalLayout layout = new HorizontalLayout(yellow, red, trendWeeks, trendMinIncrease);
        layout.setWrap(true);
        return layout;
    }

    private Component factorFields() {
        VerticalLayout rows = new VerticalLayout();
        rows.setPadding(false);
        rows.setSpacing(false);
        for (IndicatorCode code : IndicatorCode.values()) {
            NumberField factor = new NumberField();
            factor.setMin(0);
            factor.setMax(ConfigDraft.MAX_FACTOR);
            factor.setStep(ConfigDraft.FACTOR_STEP);
            factor.setStepButtonsVisible(true);
            factor.setWidth("9rem");
            factor.setAriaLabel("Gewichtsfaktor " + code.getName());
            factors.put(code, factor);
            Span name = new Span(code.getName() + " – „" + code.getRiskLabel() + "“");
            name.setWidth("26rem");
            Span learned = new Span(model.map(m -> String.format(GERMAN, "gelerntes Gewicht %.3f",
                    m.parameter(code).getWeight())).orElse("kein Modell"));
            learned.setWidth("12rem");
            Span effective = new Span();
            factor.addValueChangeListener(event -> effective.setText(effectiveText(code, event.getValue())));
            HorizontalLayout row = new HorizontalLayout(name, learned, factor, effective);
            row.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
            rows.add(row);
        }
        return rows;
    }

    private String effectiveText(IndicatorCode code, Double factor) {
        if (factor == null) {
            return "";
        }
        if (factor == 0) {
            return "ausgeschaltet";
        }
        return model.map(m -> String.format(GERMAN, "wirksam %.3f", factor * m.parameter(code).getWeight()))
                .orElse("");
    }

    private Component buttons() {
        Button previewButton = new Button("Vorschau berechnen", event -> showPreview());
        Button save = new Button("Speichern …", event -> openSaveDialog());
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button defaults = new Button("Auf Standardwerte zurücksetzen", event -> {
            fill(ConfigDraft.defaults());
            Notification.show("Standardwerte eingetragen – noch nicht gespeichert", 3000,
                    Notification.Position.BOTTOM_START);
        });
        Button discard = new Button("Eingaben verwerfen", event -> loadCurrent());
        discard.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        HorizontalLayout layout = new HorizontalLayout(previewButton, save, defaults, discard);
        layout.setWrap(true);
        return layout;
    }

    private void loadCurrent() {
        Optional<ConfigVersion> current = configService.currentConfig();
        current.ifPresent(version -> {
            fill(ConfigDraft.of(version));
            currentInfo.setText(String.format("Aktuell gültig: Version %d vom %s (%s)", version.getId(),
                    TIMESTAMP.format(version.getCreatedAt()), version.getSource()));
        });
        versions.setItems(configService.versions());
        preview.removeAll();
        showErrors(List.of());
    }

    private void fill(ConfigDraft draft) {
        yellow.setValue(draft.yellowThreshold());
        red.setValue(draft.redThreshold());
        trendWeeks.setValue(draft.trendWeeks());
        trendMinIncrease.setValue(draft.trendMinIncrease());
        factors.forEach((code, field) -> field.setValue(draft.factor(code)));
        preview.removeAll();
    }

    private ConfigDraft draft() {
        Map<IndicatorCode, Double> values = new EnumMap<>(IndicatorCode.class);
        factors.forEach((code, field) -> values.put(code, field.getValue()));
        return new ConfigDraft(yellow.getValue(), red.getValue(), trendWeeks.getValue(), trendMinIncrease.getValue(),
                values);
    }

    private void showPreview() {
        preview.removeAll();
        try {
            Optional<Preview> result = previewService.preview(draft());
            showErrors(List.of());
            if (result.isEmpty()) {
                preview.add(new Paragraph("Noch keine Bewertungen vorhanden."));
                return;
            }
            renderPreview(result.get());
        } catch (ConfigValidationException e) {
            showErrors(e.errors());
        }
    }

    private void renderPreview(Preview result) {
        preview.add(new H3("Vorschau für " + result.weekLabel() + " (nichts gespeichert)"));
        HorizontalLayout counts = new HorizontalLayout();
        for (WarningLevel level : WarningLevel.values()) {
            Span chip = new Span(level.getLabel());
            chip.addClassNames("level-chip", PortfolioView.levelClass(level));
            Div box = new Div(chip, new Span(" " + result.countsBefore().get(level) + " → "
                    + result.countsAfter().get(level) + " Projekte"));
            box.addClassName("kpi");
            counts.add(box);
        }
        counts.setWrap(true);
        preview.add(counts);
        if (result.changes().isEmpty()) {
            preview.add(new Paragraph("Kein Projekt wechselt die Stufe."));
            return;
        }
        Grid<LevelChange> changes = new Grid<>();
        changes.addColumn(change -> change.projectName().contains(change.projectId()) ? change.projectName()
                : change.projectName() + " (" + change.projectId() + ")").setHeader("Projekt").setFlexGrow(1);
        changes.addColumn(change -> change.before().getLabel()).setHeader("bisher").setWidth("11rem").setFlexGrow(0);
        changes.addColumn(change -> change.after().getLabel()).setHeader("neu").setWidth("11rem").setFlexGrow(0);
        changes.addColumn(change -> ScoreFormat.text(change.scoreBefore()) + " → " + ScoreFormat.text(change.scoreAfter()))
                .setHeader(AiLabels.header("Risikowert")).setWidth("9rem").setFlexGrow(0);
        changes.setItems(result.changes());
        changes.addThemeVariants(GridVariant.LUMO_COMPACT);
        changes.setAllRowsVisible(true);
        preview.add(new Paragraph(result.changes().size() + " Projekte wechseln die Stufe:"), changes);
    }

    private void openSaveDialog() {
        ConfigDraft draft = draft();
        List<String> invalid = draft.validate();
        if (!invalid.isEmpty()) {
            showErrors(invalid);
            return;
        }
        showErrors(List.of());
        new JustificationDialog("Konfiguration speichern", "Es wird eine neue Version angelegt und alle Projekte "
                + "werden neu bewertet. Neue Alerts entstehen nur für die aktuellste Woche.",
                "Begründung (Pflicht, mind. " + ConfigService.MIN_REASON_LENGTH + " Zeichen)", true, "Speichern",
                (role, reason) -> configService.save(draft, role, reason), this::afterSave).open();
    }

    private void afterSave() {
        Notification.show("Neue Konfigurationsversion gespeichert, Projekte neu bewertet", 4000,
                Notification.Position.BOTTOM_START);
        ComponentUtil.fireEvent(UI.getCurrent(), new AlertsChangedEvent(UI.getCurrent()));
        loadCurrent();
    }

    private void configureVersions() {
        versions.addColumn(row -> row.version().getId()).setHeader("Version").setWidth("6rem").setFlexGrow(0);
        versions.addColumn(row -> TIMESTAMP.format(row.version().getCreatedAt())).setHeader("Zeitpunkt")
                .setWidth("10rem").setFlexGrow(0);
        versions.addColumn(row -> row.version().getSource()).setHeader("Quelle").setWidth("12rem").setFlexGrow(0);
        versions.addColumn(row -> row.version().getCreatedByRole() == null ? "System"
                : row.version().getCreatedByRole().getLabel()).setHeader("Rolle").setWidth("9rem").setFlexGrow(0);
        versions.addColumn(row -> row.version().getReason() == null ? "–" : row.version().getReason())
                .setHeader("Begründung").setFlexGrow(1);
        versions.addColumn(row -> String.join("; ", row.differences())).setHeader("Unterschiede zur Vorversion")
                .setFlexGrow(1);
        versions.addComponentColumn(this::restoreButton).setHeader("").setWidth("13rem").setFlexGrow(0);
        versions.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT, GridVariant.LUMO_COMPACT);
        versions.setAllRowsVisible(true);
    }

    private Component restoreButton(VersionRow row) {
        boolean current = configService.currentConfig().map(c -> c.getId().equals(row.version().getId())).orElse(false);
        if (current) {
            return new Span("aktuell gültig");
        }
        Button restore = new Button("Diese Version wiederherstellen", event ->
                new JustificationDialog("Version " + row.version().getId() + " wiederherstellen",
                        "Es wird eine neue Version mit den Werten von Version " + row.version().getId()
                                + " angelegt; keine Version wird überschrieben oder gelöscht.",
                        "Begründung (Pflicht, mind. " + ConfigService.MIN_REASON_LENGTH + " Zeichen)", true,
                        "Wiederherstellen", (role, reason) -> configService.restore(row.version().getId(), role, reason),
                        this::afterSave).open());
        restore.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        return restore;
    }

    private void showErrors(List<String> messages) {
        errors.removeAll();
        errors.setVisible(!messages.isEmpty());
        if (!messages.isEmpty()) {
            UnorderedList list = new UnorderedList();
            messages.forEach(message -> list.add(new ListItem(message)));
            errors.add(new Span("Bitte die Eingaben prüfen:"), list);
        }
    }
}
