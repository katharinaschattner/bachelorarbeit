package at.technikum.wi23b097.fruehwarnsystem.alert;

/**
 * Eine Aktion auf einen Alert ist nicht zulässig (z. B. Verwerfen ohne ausreichende Begründung). Die Meldung ist
 * deutsch und wird in der Oberfläche angezeigt.
 * <p>
 * Umsetzung FA-16.
 */
public class AlertActionException extends RuntimeException {

    public AlertActionException(String message) {
        super(message);
    }
}
