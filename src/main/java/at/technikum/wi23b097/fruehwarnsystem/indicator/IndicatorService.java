package at.technikum.wi23b097.fruehwarnsystem.indicator;

import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.RoleCapacityRepository;
import at.technikum.wi23b097.fruehwarnsystem.domain.WeeklySnapshotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Berechnet die Frühindikatoren aller Projekte aus dem gespeicherten Datenstand.
 * <p>
 * Umsetzung FA-02 und FA-14 (teilw.). Die Indikatoren werden nicht gespeichert, sondern bei Bedarf aus den
 * Wochenständen berechnet; die Speicherung der Bewertungen folgt mit der Bewertungslogik.
 */
@Service
public class IndicatorService {

    private final ProjectRepository projectRepository;
    private final WeeklySnapshotRepository snapshotRepository;
    private final RoleCapacityRepository capacityRepository;

    public IndicatorService(ProjectRepository projectRepository, WeeklySnapshotRepository snapshotRepository,
                            RoleCapacityRepository capacityRepository) {
        this.projectRepository = projectRepository;
        this.snapshotRepository = snapshotRepository;
        this.capacityRepository = capacityRepository;
    }

    /** Indikatoren je Projekt (nach Projekt-ID sortiert) für alle Wochen. */
    @Transactional(readOnly = true)
    public Map<String, List<IndicatorSet>> calculateAll() {
        return IndicatorCalculator.calculateDataset(projectRepository.findAll(), snapshotRepository.findAll(),
                capacityRepository.findAll());
    }
}
