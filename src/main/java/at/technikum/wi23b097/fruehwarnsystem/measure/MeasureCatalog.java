package at.technikum.wi23b097.fruehwarnsystem.measure;

import at.technikum.wi23b097.fruehwarnsystem.domain.MeasureStrategy;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Maßnahmenkatalog aus einer JSON-Datei, Standard {@code classpath:massnahmenkatalog.json}.
 * <p>
 * Umsetzung FA-16 (Grundlage der Maßnahmenvorschläge) und FA-07 (ohne Programmänderung anpassbar): Über
 * {@code app.measures.catalog} kann auch eine Datei außerhalb des JARs angegeben werden, z. B.
 * {@code file:./massnahmenkatalog.json}. Der Katalog wird beim Start gelesen und geprüft; ein fehlerhafter Eintrag
 * verhindert den Start mit einer deutschen Meldung, statt stillschweigend übersprungen zu werden. Das Feld
 * {@code quelle} (Quellenangabe) ist optional.
 */
@Component
public class MeasureCatalog {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final List<MeasureCatalogEntry> entries;

    public MeasureCatalog(@Value("${app.measures.catalog:classpath:massnahmenkatalog.json}") Resource resource) {
        try (InputStream input = resource.getInputStream()) {
            this.entries = parse(input, resource.getDescription());
        } catch (IOException e) {
            throw new UncheckedIOException("Maßnahmenkatalog nicht lesbar: " + resource.getDescription(), e);
        }
    }

    /** Alle Einträge in der Reihenfolge der Datei. */
    public List<MeasureCatalogEntry> entries() {
        return entries;
    }

    public Optional<MeasureCatalogEntry> find(String code) {
        return entries.stream().filter(entry -> entry.code().equals(code)).findFirst();
    }

    /**
     * Liest und prüft den Katalog.
     *
     * @param source Bezeichnung der Quelle für Fehlermeldungen
     * @throws IllegalArgumentException bei ungültigem Inhalt
     */
    static List<MeasureCatalogEntry> parse(InputStream input, String source) {
        JsonNode measures;
        try {
            measures = JSON.readTree(input).path("measures");
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Maßnahmenkatalog " + source + " ist kein gültiges JSON: "
                    + e.getOriginalMessage(), e);
        }
        if (!measures.isArray()) {
            throw new IllegalArgumentException("Maßnahmenkatalog " + source + ": Liste \"measures\" fehlt.");
        }
        List<MeasureCatalogEntry> result = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        int position = 0;
        for (JsonNode node : measures.values()) {
            position++;
            String where = "Maßnahmenkatalog " + source + ", Eintrag " + position;
            String code = required(node, "code", where);
            if (!codes.add(code)) {
                throw new IllegalArgumentException(where + ": Code \"" + code + "\" ist doppelt.");
            }
            result.add(new MeasureCatalogEntry(code, indicator(required(node, "indicator", where), where),
                    strategy(required(node, "strategy", where), where), required(node, "text", where),
                    level(required(node, "minLevel", where), where), optional(node, "quelle")));
        }
        return List.copyOf(result);
    }

    private static String required(JsonNode node, String field, String where) {
        String value = node.path(field).asString("").strip();
        if (value.isEmpty()) {
            throw new IllegalArgumentException(where + ": Feld \"" + field + "\" fehlt oder ist leer.");
        }
        return value;
    }

    /** Optionales Textfeld; fehlend oder leer ergibt {@code null}. */
    private static String optional(JsonNode node, String field) {
        String value = node.path(field).asString("").strip();
        return value.isEmpty() ? null : value;
    }

    private static IndicatorCode indicator(String value, String where) {
        try {
            return IndicatorCode.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(where + ": unbekannter Indikator \"" + value + "\".", e);
        }
    }

    private static MeasureStrategy strategy(String value, String where) {
        return MeasureStrategy.fromLabel(value).orElseThrow(() -> new IllegalArgumentException(where
                + ": unbekannte Strategie \"" + value + "\" (erlaubt: vermeiden, übertragen, mindern, akzeptieren, "
                + "eskalieren)."));
    }

    /** „GELB“ oder „ROT“; Grün ist nicht erlaubt, weil bei Grün nichts vorgeschlagen wird. */
    private static WarningLevel level(String value, String where) {
        return switch (value.toUpperCase()) {
            case "GELB" -> WarningLevel.YELLOW;
            case "ROT" -> WarningLevel.RED;
            default -> throw new IllegalArgumentException(where + ": unbekannte Mindeststufe \"" + value
                    + "\" (erlaubt: GELB, ROT).");
        };
    }
}
