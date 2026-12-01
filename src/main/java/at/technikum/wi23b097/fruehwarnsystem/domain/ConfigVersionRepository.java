package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Zugriff auf Konfigurationsversionen (TA-05). */
public interface ConfigVersionRepository extends JpaRepository<ConfigVersion, Long> {

    /** Zuletzt angelegte Konfigurationsversion. */
    Optional<ConfigVersion> findTopByOrderByIdDesc();

    /** Zuletzt angelegte Version einer Herkunft (z. B. „application.properties“). */
    Optional<ConfigVersion> findTopBySourceOrderByIdDesc(String source);
}
