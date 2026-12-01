package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Zugriff auf gespeicherte Bewertungen (FA-01, TA-05). */
public interface AssessmentRepository extends JpaRepository<Assessment, Long> {

    List<Assessment> findByProjectIdOrderByWeek(String projectId);
}
