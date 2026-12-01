package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Zugriff auf die Entscheidungen über Maßnahmenvorschläge (FA-16). */
public interface MeasureDecisionRepository extends JpaRepository<MeasureDecision, Long> {

    List<MeasureDecision> findByProjectIdAndWeekOrderById(String projectId, int week);

    boolean existsByProjectIdAndWeekAndMeasureCode(String projectId, int week, String measureCode);
}
