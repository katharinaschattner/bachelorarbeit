package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Zugriff auf Modellversionen (TA-05). */
public interface ModelVersionRepository extends JpaRepository<ModelVersion, Long> {

    /** Zuletzt trainierte Modellversion. */
    Optional<ModelVersion> findTopByOrderByIdDesc();
}
