package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Zugriff auf Wochenstände (TA-02). */
public interface WeeklySnapshotRepository extends JpaRepository<WeeklySnapshot, Long> {

    List<WeeklySnapshot> findByProjectIdOrderByWeek(String projectId);
}
