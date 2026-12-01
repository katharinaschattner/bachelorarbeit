package at.technikum.wi23b097.fruehwarnsystem.ui;

import com.vaadin.flow.component.ComponentEvent;
import com.vaadin.flow.component.UI;

/**
 * Wird nach einer Aktion auf einen Alert an der UI ausgelöst, damit z. B. der Zähler offener Alerts in der
 * Navigation sofort aktualisiert wird.
 * <p>
 * Umsetzung FA-16 / FA-12 (aktueller Zähler offener Alerts).
 */
public class AlertsChangedEvent extends ComponentEvent<UI> {

    public AlertsChangedEvent(UI source) {
        super(source, false);
    }
}
