package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Zugriff auf den Verlauf der Alerts (FA-16). */
public interface AlertEventRepository extends JpaRepository<AlertEvent, Long> {

    List<AlertEvent> findByAlertIdOrderById(Long alertId);
}
