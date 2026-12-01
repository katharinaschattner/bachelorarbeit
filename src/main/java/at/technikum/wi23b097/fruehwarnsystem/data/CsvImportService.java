package at.technikum.wi23b097.fruehwarnsystem.data;

import at.technikum.wi23b097.fruehwarnsystem.audit.AuditService;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacityRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.Reader;
import java.nio.file.Path;
import java.time.Clock;

/**
 * Import der Projektdaten aus CSV-Dateien mit anschließender Datenqualitätsprüfung.
 * <p>
 * Umsetzung TA-01 (teilw.), TA-02, TA-03, FA-21, FA-01 und TA-06 (teilw.). Ein Import umfasst drei Dateien
 * ({@value ProjectCsvMapper#FILE_NAME}, {@value SnapshotQualityChecker#FILE_NAME},
 * {@value CapacityQualityChecker#FILE_NAME}) und stellt einen <b>vollständigen Datenstand</b> dar:
 * Projekte, Wochenstände und Rollenkapazitäten werden in derselben Transaktion ersetzt; Alerts, Entscheidungen
 * und das Audit-Log bleiben erhalten (Konzept Abschnitt 6). Danach werden alle Projekte neu bewertet
 * ({@link DataImportedEvent}). Ist eine Datei formal ungültig (z. B. fehlende Spalten), wird der Import
 * abgebrochen und der bisherige Bestand bleibt erhalten.
 */
@Service
public class CsvImportService {

    private static final Logger LOG = LoggerFactory.getLogger(CsvImportService.class);

    private final ProjectRepository projectRepository;
    private final WeeklySnapshotRepository snapshotRepository;
    private final RoleCapacityRepository capacityRepository;
    private final Clock clock;
    private final AuditService auditService;
    private final ApplicationEventPublisher events;

    public CsvImportService(ProjectRepository projectRepository, WeeklySnapshotRepository snapshotRepository,
                            RoleCapacityRepository capacityRepository, Clock clock, AuditService auditService,
                            ApplicationEventPublisher events) {
        this.projectRepository = projectRepository;
        this.snapshotRepository = snapshotRepository;
        this.capacityRepository = capacityRepository;
        this.clock = clock;
        this.auditService = auditService;
        this.events = events;
    }

    /** Importiert die drei CSV-Dateien aus einem Verzeichnis; Quelle ist der Verzeichnispfad. */
    @Transactional
    public ImportReport importDirectory(Path directory) {
        return store(CsvDatasetReader.readDirectory(directory, clock.instant()));
    }

    /**
     * Importiert die drei CSV-Inhalte.
     *
     * @param source Bezeichnung der Datenquelle (wird je Wochenstand gespeichert, FA-21)
     * @throws CsvFormatException wenn eine Datei formal ungültig ist
     */
    @Transactional
    public ImportReport importCsv(Reader projects, Reader snapshots, Reader capacities, String source) {
        return store(CsvDatasetReader.read(projects, snapshots, capacities, source, clock.instant()));
    }

    private ImportReport store(CsvDatasetReader.Dataset dataset) {
        snapshotRepository.deleteAll();
        capacityRepository.deleteAll();
        projectRepository.deleteAll();
        // Löschungen vor den neuen Zeilen in die Datenbank schreiben, sonst kollidieren gleiche Schlüssel
        projectRepository.flush();
        projectRepository.saveAll(dataset.projects());
        snapshotRepository.saveAll(dataset.snapshots());
        capacityRepository.saveAll(dataset.capacities());

        ImportReport report = dataset.report();
        LOG.info(report.summary());
        report.getIssues().forEach(issue -> LOG.debug(issue.toString()));
        auditService.log(AuditEntry.Category.IMPORT, "Datenimport", report.summary());
        // Neubewertung aller Projekte (FA-01); Alerts, Entscheidungen und Audit-Log bleiben erhalten
        events.publishEvent(new DataImportedEvent(report));
        return report;
    }
}
