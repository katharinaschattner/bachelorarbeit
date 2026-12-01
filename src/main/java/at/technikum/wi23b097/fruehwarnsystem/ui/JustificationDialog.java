package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.alert.AlertActionException;
import at.technikum.wi23b097.fruehwarnsystem.config.ConfigValidationException;
import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.measure.MeasureDecisionException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.server.VaadinSession;

import java.util.function.BiConsumer;

/**
 * Dialog für Nutzeraktionen mit Rolle und Begründung bzw. Kommentar (Alerts, Konfiguration, Maßnahmenvorschläge).
 * <p>
 * Umsetzung FA-16, FA-07 und TA-10: Statt eines Namens wird eine Rolle gewählt (für die Sitzung vorbelegt). Die
 * fachlichen Regeln prüft der jeweilige Service; dessen deutsche Meldungen erscheinen im Dialog.
 */
public class JustificationDialog extends Dialog {

    private static final String ROLE_ATTRIBUTE = "fruehwarnsystem.role";

    /**
     * @param action    führt die Aktion aus (Rolle, Text); wirft bei unzulässigen Eingaben eine Ausnahme
     * @param onSuccess wird nach erfolgreicher Ausführung aufgerufen
     */
    public JustificationDialog(String title, String info, String textLabel, boolean textRequired, String confirmLabel,
                               BiConsumer<ActorRole, String> action, Runnable onSuccess) {
        setHeaderTitle(title);
        Select<ActorRole> role = new Select<>();
        role.setLabel("Ihre Rolle (es wird kein Name gespeichert)");
        role.setItems(ActorRole.values());
        role.setItemLabelGenerator(ActorRole::getLabel);
        role.setValue(rememberedRole());
        role.setWidthFull();
        TextArea text = new TextArea(textLabel);
        text.setWidthFull();
        text.setRequiredIndicatorVisible(textRequired);
        text.setMinHeight("6rem");

        Button execute = new Button(confirmLabel, event -> {
            try {
                action.accept(role.getValue(), text.getValue());
                VaadinSession.getCurrent().setAttribute(ROLE_ATTRIBUTE, role.getValue());
                close();
                onSuccess.run();
            } catch (AlertActionException | ConfigValidationException | MeasureDecisionException e) {
                text.setInvalid(true);
                text.setErrorMessage(e.getMessage());
            }
        });
        execute.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        VerticalLayout content = new VerticalLayout(new Paragraph(info), role, text);
        content.setPadding(false);
        add(content);
        getFooter().add(new Button("Abbrechen", event -> close()), execute);
        setWidth("36rem");
    }

    private static ActorRole rememberedRole() {
        VaadinSession session = VaadinSession.getCurrent();
        Object role = session == null ? null : session.getAttribute(ROLE_ATTRIBUTE);
        return role instanceof ActorRole actorRole ? actorRole : null;
    }
}
