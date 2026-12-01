package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

/** Zugriff auf Projektstammdaten (TA-02). */
public interface ProjectRepository extends JpaRepository<Project, String> {
}
