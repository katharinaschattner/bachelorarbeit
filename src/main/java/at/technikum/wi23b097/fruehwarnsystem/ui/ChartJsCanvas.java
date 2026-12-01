package at.technikum.wi23b097.fruehwarnsystem.ui;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.dom.Element;

/**
 * Zeichenfläche für ein Chart.js-Diagramm (Chart.js 4, MIT-Lizenz, als WebJar lokal ausgeliefert, kein CDN).
 * <p>
 * Umsetzung FA-05 und FA-10 (Diagramme in der Projektdetailansicht). Chart.js wird beim ersten Diagramm einmal
 * geladen; die Konfiguration kommt als JSON aus {@link at.technikum.wi23b097.fruehwarnsystem.portfolio.ChartConfigs}.
 */
public class ChartJsCanvas extends Div {

    /** Pfad des WebJars; die Version muss zu {@code chartjs.version} in der pom.xml passen. */
    static final String CHART_JS_URL = "webjars/chart.js/4.5.1/dist/chart.umd.min.js";

    private static final String RENDER_SCRIPT = """
            const host = $0;
            const config = JSON.parse($1);
            const draw = () => {
              if (host.$chart) { host.$chart.destroy(); }
              host.$chart = new window.Chart(host.querySelector('canvas'), config);
            };
            if (window.Chart) { draw(); return; }
            let script = document.getElementById('chartjs-library');
            if (!script) {
              script = document.createElement('script');
              script.id = 'chartjs-library';
              script.src = $2;
              document.head.appendChild(script);
            }
            script.addEventListener('load', draw);
            """;

    private String config;

    /**
     * @param height  Höhe der Zeichenfläche, z. B. „320px“
     * @param ariaLabel Beschreibung des Diagramms für Screenreader
     */
    public ChartJsCanvas(String height, String ariaLabel) {
        setWidthFull();
        setHeight(height);
        getStyle().set("position", "relative");
        Element canvas = new Element("canvas");
        canvas.setAttribute("role", "img");
        canvas.setAttribute("aria-label", ariaLabel);
        getElement().appendChild(canvas);
    }

    /** Setzt die Chart.js-Konfiguration (JSON) und zeichnet neu. */
    public void setConfig(String config) {
        this.config = config;
        if (isAttached()) {
            render();
        }
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        if (config != null) {
            render();
        }
    }

    private void render() {
        getElement().executeJs(RENDER_SCRIPT, getElement(), config, CHART_JS_URL);
    }
}
