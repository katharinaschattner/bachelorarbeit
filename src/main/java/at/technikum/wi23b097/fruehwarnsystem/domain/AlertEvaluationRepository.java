package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

/** Zugriff auf die bereits ausgewerteten Projektwochen (FA-04). */
public interface AlertEvaluationRepository extends JpaRepository<AlertEvaluation, Long> {
}
