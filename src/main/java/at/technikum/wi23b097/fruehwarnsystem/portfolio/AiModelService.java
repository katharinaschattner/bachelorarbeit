package at.technikum.wi23b097.fruehwarnsystem.portfolio;

import at.technikum.wi23b097.fruehwarnsystem.domain.ModelVersionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Liest die aktive Modellversion für die Ansicht „So arbeitet die KI“.
 * <p>
 * Umsetzung TA-04 und TA-05. Aktiv ist wie bei der Bewertung die zuletzt trainierte Modellversion; die Methode
 * liest nur.
 */
@Service
public class AiModelService {

    private final ModelVersionRepository repository;

    public AiModelService(ModelVersionRepository repository) {
        this.repository = repository;
    }

    /** Angaben zur aktiven Modellversion; leer, wenn noch kein Modell trainiert wurde. */
    @Transactional(readOnly = true)
    public Optional<AiModelInfo> activeModel() {
        return repository.findTopByOrderByIdDesc().map(AiModelInfo::of);
    }
}
