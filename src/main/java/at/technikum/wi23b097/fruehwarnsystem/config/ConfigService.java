package at.technikum.wi23b097.fruehwarnsystem.config;

import at.technikum.wi23b097.fruehwarnsystem.audit.AuditService;
import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersion;
import at.technikum.wi23b097.fruehwarnsystem.domain.ConfigVersionRepository;
import at.technikum.wi23b097.fruehwarnsystem.indicator.IndicatorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Verwaltet die Konfigurationsversionen.
 * <p>
 * Umsetzung FA-07 (Gewichte und Schwellen ohne Programmänderung anpassbar), TA-05 (Versionierung: keine Version wird
 * überschrieben oder gelöscht), TA-06 (Audit-Eintrag je Änderung) und TA-10 (Rolle statt Name):
 * <ul>
 *     <li>{@code application.properties} liefert nur die <b>Startwerte</b>: Eine Version daraus entsteht beim Start,
 *     wenn es noch keine gibt oder sich die Properties seit der letzten daraus angelegten Version geändert haben.
 *     In der Oberfläche gespeicherte Versionen werden beim Neustart nicht überschrieben.</li>
 *     <li>Speichern in der Oberfläche verlangt eine gültige Konfiguration, eine Rolle und eine Begründung mit
 *     mindestens {@value #MIN_REASON_LENGTH} Zeichen und löst die Neubewertung aus ({@link ConfigChangedEvent}).</li>
 *     <li>Wiederherstellen erzeugt eine neue Version mit den Werten der alten.</li>
 * </ul>
 */
@Service
public class ConfigService {

    static final String SOURCE_PROPERTIES = "application.properties";
    static final String SOURCE_UI = "Oberfläche";

    /** Mindestlänge der Begründung (wie bei Alerts). */
    public static final int MIN_REASON_LENGTH = 10;

    /** Eine Version mit den Unterschieden zur Vorversion (für die Versionsliste). */
    public record VersionRow(ConfigVersion version, List<String> differences) {
    }

    private final ConfigVersionRepository repository;
    private final ConfigSettings settings;
    private final AuditService auditService;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ConfigService(ConfigVersionRepository repository, ConfigSettings settings, AuditService auditService,
                         ApplicationEventPublisher events, Clock clock) {
        this.repository = repository;
        this.settings = settings;
        this.auditService = auditService;
        this.events = events;
        this.clock = clock;
    }

    /** Aktuelle Version; legt beim ersten Start bzw. nach geänderten Properties eine Version aus den Startwerten an. */
    @Transactional
    public ConfigVersion ensureCurrentConfig() {
        ConfigVersion fromProperties = new ConfigVersion(clock.instant(), SOURCE_PROPERTIES, settings.yellowThreshold(),
                settings.redThreshold(), settings.trendWeeks(), settings.trendMinIncrease(), settings.weightFactors());
        Optional<ConfigVersion> latest = repository.findTopByOrderByIdDesc();
        Optional<ConfigVersion> latestFromProperties = repository.findTopBySourceOrderByIdDesc(SOURCE_PROPERTIES);
        if (latest.isPresent() && (latestFromProperties.isEmpty()
                || latestFromProperties.get().hasSameSettings(fromProperties))) {
            return latest.get();
        }
        ConfigVersion saved = repository.save(fromProperties);
        auditService.log(AuditEntry.Category.CONFIG, "Konfigurationsversion " + saved.getId(),
                "Konfigurationsversion " + saved.getId() + " aus application.properties angelegt: " + describe(saved));
        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<ConfigVersion> currentConfig() {
        return repository.findTopByOrderByIdDesc();
    }

    /** Speichert einen Entwurf als neue Version und bewertet danach alle Projekte neu. */
    @Transactional
    public ConfigVersion save(ConfigDraft draft, ActorRole role, String reason) {
        return save(draft, role, reason, SOURCE_UI);
    }

    /** Legt eine neue Version mit den Werten einer früheren Version an (die alte bleibt unverändert). */
    @Transactional
    public ConfigVersion restore(Long versionId, ActorRole role, String reason) {
        ConfigVersion old = repository.findById(versionId)
                .orElseThrow(() -> new ConfigValidationException(List.of("Version " + versionId + " gibt es nicht.")));
        return save(ConfigDraft.of(old), role, reason, "Wiederherstellung von Version " + versionId);
    }

    /** Alle Versionen, neueste zuerst, mit den Unterschieden zur jeweiligen Vorversion. */
    @Transactional(readOnly = true)
    public List<VersionRow> versions() {
        List<ConfigVersion> ascending = repository.findAll(Sort.by("id"));
        List<VersionRow> rows = new ArrayList<>();
        for (int i = ascending.size() - 1; i >= 0; i--) {
            rows.add(new VersionRow(ascending.get(i), i == 0 ? List.of("erste Version")
                    : differences(ascending.get(i - 1), ascending.get(i))));
        }
        return rows;
    }

    /** Fachliche Unterschiede zwischen zwei Versionen, z. B. „Rot ab 70 → 65“. */
    static List<String> differences(ConfigVersion before, ConfigVersion after) {
        List<String> differences = new ArrayList<>();
        if (before.getYellowThreshold() != after.getYellowThreshold()) {
            differences.add("Gelb ab " + ConfigDraft.format(before.getYellowThreshold()) + " → "
                    + ConfigDraft.format(after.getYellowThreshold()));
        }
        if (before.getRedThreshold() != after.getRedThreshold()) {
            differences.add("Rot ab " + ConfigDraft.format(before.getRedThreshold()) + " → "
                    + ConfigDraft.format(after.getRedThreshold()));
        }
        if (before.getTrendWeeks() != after.getTrendWeeks()) {
            differences.add("Trend " + before.getTrendWeeks() + " → " + after.getTrendWeeks() + " Wochen");
        }
        if (before.getTrendMinIncrease() != after.getTrendMinIncrease()) {
            differences.add("Mindestanstieg " + ConfigDraft.format(before.getTrendMinIncrease()) + " → "
                    + ConfigDraft.format(after.getTrendMinIncrease()) + " Punkte");
        }
        for (IndicatorCode code : IndicatorCode.values()) {
            if (before.factor(code) != after.factor(code)) {
                differences.add(String.format(Locale.GERMANY, "Gewichtsfaktor %s %.1f → %.1f", code.getName(),
                        before.factor(code), after.factor(code)));
            }
        }
        return differences.isEmpty() ? List.of("keine Änderung der Werte") : differences;
    }

    private ConfigVersion save(ConfigDraft draft, ActorRole role, String reason, String source) {
        List<String> errors = new ArrayList<>(draft.validate());
        if (role == null) {
            errors.add("Bitte eine Rolle wählen.");
        }
        String text = reason == null ? "" : reason.strip();
        if (text.length() < MIN_REASON_LENGTH) {
            errors.add("Bitte die Änderung mit mindestens " + MIN_REASON_LENGTH + " Zeichen begründen.");
        }
        if (!errors.isEmpty()) {
            throw new ConfigValidationException(errors);
        }
        ConfigVersion previous = repository.findTopByOrderByIdDesc().orElse(null);
        ConfigVersion saved = repository.save(new ConfigVersion(clock.instant(), source, role, text,
                draft.yellowThreshold(), draft.redThreshold(), draft.trendWeeks(), draft.trendMinIncrease(),
                draft.completeFactors()));
        String changes = previous == null ? describe(saved) : String.join("; ", differences(previous, saved));
        auditService.log(AuditEntry.Category.CONFIG, "Konfigurationsversion " + saved.getId(), null, role,
                "Konfigurationsversion " + saved.getId() + " angelegt (" + source + "): " + changes
                        + " – Begründung: " + text);
        events.publishEvent(new ConfigChangedEvent(saved));
        return saved;
    }

    private static String describe(ConfigVersion version) {
        return String.format(Locale.GERMANY, "Gelb ab %s, Rot ab %s, Trend %d Wochen / %s Punkte, Gewichtsfaktoren %s",
                ConfigDraft.format(version.getYellowThreshold()), ConfigDraft.format(version.getRedThreshold()),
                version.getTrendWeeks(), ConfigDraft.format(version.getTrendMinIncrease()), version.getWeightFactors());
    }
}
