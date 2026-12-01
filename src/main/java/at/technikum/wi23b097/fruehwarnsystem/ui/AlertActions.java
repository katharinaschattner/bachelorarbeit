package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.alert.AlertService;
import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;

/**
 * Aktionen zu einem Alert (bestätigen, verwerfen, wieder öffnen, kommentieren) mit Eingabedialog.
 * <p>
 * Umsetzung FA-16 und TA-10: Wird in der Alert-Ansicht und in der Projektdetailansicht verwendet (eine
 * Implementierung). Rolle und Begründung fragt {@link JustificationDialog} ab; die fachlichen Regeln prüft
 * {@link AlertService}.
 */
public class AlertActions extends HorizontalLayout {

    /** Eine Aktion des Dialogs. */
    private enum Action {
        CONFIRM("Bestätigen", "Kommentar (optional)", false),
        DISMISS("Verwerfen", "Begründung (Pflicht, mind. " + AlertService.MIN_REASON_LENGTH + " Zeichen)", true),
        REOPEN("Wieder öffnen", "Begründung (Pflicht, mind. " + AlertService.MIN_REASON_LENGTH + " Zeichen)", true),
        COMMENT("Kommentieren", "Kommentar", true);

        private final String label;
        private final String textLabel;
        private final boolean textRequired;

        Action(String label, String textLabel, boolean textRequired) {
            this.label = label;
            this.textLabel = textLabel;
            this.textRequired = textRequired;
        }
    }

    private final AlertService service;
    private final Long alertId;
    private final String description;
    private final Runnable onChange;

    /**
     * @param description kurze Beschreibung für den Dialogtitel, z. B. „P009, KW 14/2026, Rot“
     * @param onChange    wird nach einer erfolgreichen Aktion aufgerufen (Ansicht neu laden)
     */
    public AlertActions(AlertService service, Long alertId, Alert.Status status, String description,
                        Runnable onChange) {
        this.service = service;
        this.alertId = alertId;
        this.description = description;
        this.onChange = onChange;
        setSpacing(false);
        getStyle().set("gap", "var(--lumo-space-xs)").set("flex-wrap", "wrap");
        if (status == Alert.Status.OPEN) {
            add(button(Action.CONFIRM, ButtonVariant.LUMO_SUCCESS), button(Action.DISMISS, ButtonVariant.LUMO_ERROR));
        } else {
            add(button(Action.REOPEN, ButtonVariant.LUMO_CONTRAST));
        }
        add(button(Action.COMMENT, ButtonVariant.LUMO_TERTIARY));
    }

    private Button button(Action action, ButtonVariant variant) {
        Button button = new Button(action.label, event -> openDialog(action));
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, variant);
        return button;
    }

    private void openDialog(Action action) {
        new JustificationDialog(action.label + ": Alert " + description,
                "Das System löst keine Maßnahmen aus; es wird nur Ihre Entscheidung festgehalten und protokolliert.",
                action.textLabel, action.textRequired, action.label, (role, text) -> run(action, role, text), () -> {
            Notification.show("Alert " + description + ": " + action.label + " gespeichert", 3000,
                    Notification.Position.BOTTOM_START);
            ComponentUtil.fireEvent(UI.getCurrent(), new AlertsChangedEvent(UI.getCurrent()));
            onChange.run();
        }).open();
    }

    private void run(Action action, ActorRole role, String text) {
        switch (action) {
            case CONFIRM -> service.confirm(alertId, role, text);
            case DISMISS -> service.dismiss(alertId, role, text);
            case REOPEN -> service.reopen(alertId, role, text);
            case COMMENT -> service.comment(alertId, role, text);
        }
    }
}
