package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.portfolio.AiModelInfo;
import at.technikum.wi23b097.fruehwarnsystem.portfolio.AiModelService;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

/**
 * Info-Ansicht „So arbeitet die KI“: Trainingsdaten, Zielgröße, Modell, Güte und gelernte Gewichte der aktiven
 * Modellversion.
 * <p>
 * Umsetzung TA-04 (interpretierbares Modell offengelegt), TA-05 (Modellversion und Trainingsdatum) und FA-10
 * (fachliche Bezeichnungen). Alle Zahlen kommen aus der aktiven {@code ModelVersion} ({@link AiModelService}).
 * Erreichbar aus Portfolio und Projektdetail.
 */
@Route(value = AiModelView.ROUTE, layout = MainLayout.class)
@PageTitle("So arbeitet die KI – Frühwarnsystem")
public class AiModelView extends VerticalLayout {

    public static final String ROUTE = "ki-modell";

    private static final Locale GERMAN = Locale.GERMANY;
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", GERMAN).withZone(ZoneId.systemDefault());

    public AiModelView(AiModelService service) {
        H2 title = new H2("So arbeitet die KI");
        HorizontalLayout heading = new HorizontalLayout(AiLabels.icon(), title);
        heading.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.CENTER);
        heading.addClassName("ai-heading");
        add(new RouterLink("← Zurück zum Portfolio", PortfolioView.class), heading);

        Optional<AiModelInfo> model = service.activeModel();
        if (model.isEmpty()) {
            add(new Paragraph("Es wurde noch kein Modell trainiert."));
            return;
        }
        show(model.get());
    }

    private void show(AiModelInfo model) {
        add(new Paragraph("Risikowert, Warnstufe, Erklärung und KI-Prognose berechnet ein KI-Modell, das aus "
                + "abgeschlossenen Projekten gelernt hat, welche Frühindikatoren einem kritischen Projektzustand "
                + "vorausgehen. Die Entscheidung über Maßnahmen liegt immer bei Ihnen."));

        add(new H3("Trainingsdaten"), list(
                String.format(GERMAN, "%d abgeschlossene, synthetische Projekte (keine echten Kundendaten)",
                        model.totalProjects()),
                String.format(GERMAN, "davon %d Projekte zum Lernen (%,d Projektwochen) und %d Projekte zum Prüfen "
                                + "(%,d Projektwochen); die Prüfprojekte hat das Modell beim Lernen nie gesehen",
                        model.trainingProjects(), model.trainingObservations(), model.testProjects(),
                        model.testObservations()),
                "Seed " + model.seed() + " (gleicher Seed → gleiche Daten und gleiches Modell)",
                "Quelle: " + model.dataSource()));

        add(new H3("Zielgröße"), list(model.targetQuestion() + " (ja/nein je Projekt und Woche)",
                AiModelInfo.criticalDefinition()));

        add(new H3("Modell"), list(
                "Logistische Regression, selbst implementiert (ohne fremdes KI-Framework): Jeder Indikator erhält "
                        + "ein Gewicht; die Summe der gewichteten Indikatoren ergibt den Risikowert von 0 bis 100.",
                String.format(GERMAN, "Lernrate %s, %d Iterationen, L2-Regularisierung %s, ausgeglichene "
                                + "Klassengewichte", number(model.learningRate()), model.iterations(),
                        number(model.l2Strength())),
                "Der Risikowert ist eine Rangfolge des Risikos, keine kalibrierte Wahrscheinlichkeit in Prozent."));

        add(new H3("Güte auf den Prüfprojekten"), list(String.format(GERMAN, "AUC %.3f – Wahrscheinlichkeit, dass "
                + "eine Woche vor einem kritischen Zustand einen höheren Risikowert erhält als eine unkritische "
                + "Woche (1 = perfekt, 0,5 = Zufall)", model.auc())));

        add(new H3("Gelernte Gewichte"));
        ChartJsCanvas weights = new ChartJsCanvas("340px", "Gelernte Gewichte des KI-Modells je Indikator");
        weights.setConfig(model.weightChart());
        Div chart = new Div(weights);
        chart.setWidthFull();
        chart.getStyle().set("max-width", "52rem");
        add(chart, new Paragraph("Größeres Gewicht = stärkerer Einfluss auf den Risikowert, wenn der Indikator um eine "
                + "Standardabweichung schlechter wird. Gewichtsfaktoren aus der Konfiguration sind hier nicht "
                + "eingerechnet; sie wirken zusätzlich auf diese Gewichte."));

        Span version = new Span(String.format("Modellversion %d · trainiert am %s", model.modelVersionId(),
                TIMESTAMP.format(model.trainedAt())));
        version.addClassName("secondary-text");
        add(version);

        add(new H3("Was die KI nicht ist"), list(
                "keine Entscheidung: Das System schlägt Maßnahmen nur vor und löst nichts automatisch aus. Die "
                        + "Entscheidung liegt bei der Projektleitung bzw. beim PMO.",
                "keine Prozentangabe: Die Stufen der KI-Prognose beruhen auf den Schwellen der Konfiguration.",
                "Die „Trendfortschreibung“ in der Projektansicht ist eine einfache lineare Rechnung, keine KI."));
    }

    private static Component list(String... items) {
        UnorderedList list = new UnorderedList();
        for (String item : items) {
            list.add(new ListItem(item));
        }
        return list;
    }

    private static String number(double value) {
        return String.format(GERMAN, "%s", value).replace('.', ',');
    }
}
