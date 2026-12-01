package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.portfolio.AiForecast.ForecastLevel;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.shared.Tooltip;

/**
 * Einheitliche Kennzeichnung von Ergebnissen des KI-Modells in der Oberfläche.
 * <p>
 * Umsetzung TA-04 (erkennbar, dass ein gelerntes Modell die Bewertung erzeugt). Das Symbol (Zauberstab mit Funken)
 * steht nie allein, sondern immer mit Text oder Tooltip.
 */
final class AiLabels {

    static final String COMPUTED_BY_AI = "vom KI-Modell berechnet";

    private AiLabels() {
    }

    static Icon icon() {
        Icon icon = VaadinIcon.MAGIC.create();
        icon.addClassName("ai-icon");
        icon.getElement().setAttribute("aria-hidden", "true");
        return icon;
    }

    /** Hinweis mit Symbol, z. B. „vom KI-Modell berechnet“. */
    static Span badge(String text) {
        Span badge = new Span(icon(), new Span(text));
        badge.addClassName("ai-badge");
        return badge;
    }

    /** Spaltenüberschrift mit KI-Symbol und Tooltip „vom KI-Modell berechnet“. */
    static Component header(String text) {
        return header(text, COMPUTED_BY_AI);
    }

    /** Spaltenüberschrift mit KI-Symbol und eigenem Tooltip. */
    static Component header(String text, String tooltip) {
        Span header = new Span(new Span(text), icon());
        header.addClassName("ai-header");
        header.getElement().setAttribute("aria-label", text + " (" + tooltip + ")");
        Tooltip.forComponent(header).withText(tooltip);
        return header;
    }

    /** Farbe der Prognosestufe wie die entsprechende Warnstufe. */
    static String forecastClass(ForecastLevel level) {
        return switch (level) {
            case LOW -> "level-green";
            case ELEVATED -> "level-yellow";
            case HIGH -> "level-red";
        };
    }
}
