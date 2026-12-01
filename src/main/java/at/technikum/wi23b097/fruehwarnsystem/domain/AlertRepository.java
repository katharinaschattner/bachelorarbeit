package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Zugriff auf Alerts (FA-04, FA-16). */
public interface AlertRepository extends JpaRepository<Alert, Long> {

    boolean existsByProjectIdAndWeekAndLevel(String projectId, int week, WarningLevel level);

    List<Alert> findByProjectIdOrderByWeek(String projectId);
}
