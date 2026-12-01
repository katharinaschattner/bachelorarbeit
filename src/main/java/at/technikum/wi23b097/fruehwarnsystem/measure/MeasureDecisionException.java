package at.technikum.wi23b097.fruehwarnsystem.measure;

/**
 * Eine Entscheidung über einen Maßnahmenvorschlag ist nicht zulässig (z. B. Verwerfen ohne ausreichende Begründung).
 * Die Meldung ist deutsch und wird in der Oberfläche angezeigt.
 * <p>
 * Umsetzung FA-16.
 */
public class MeasureDecisionException extends RuntimeException {

    public MeasureDecisionException(String message) {
        super(message);
    }
}
