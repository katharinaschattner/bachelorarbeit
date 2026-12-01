package at.technikum.wi23b097.fruehwarnsystem.config;

import java.util.List;

/**
 * Eine Konfiguration oder Änderung ist nicht zulässig; enthält alle deutschen Fehlermeldungen für die Oberfläche.
 * <p>
 * Umsetzung FA-07 (Prüfung der Eingaben).
 */
public class ConfigValidationException extends RuntimeException {

    private final List<String> errors;

    public ConfigValidationException(List<String> errors) {
        super(String.join(" ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> errors() {
        return errors;
    }
}
