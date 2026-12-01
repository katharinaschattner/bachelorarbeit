package at.technikum.wi23b097.fruehwarnsystem.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Zugriff auf Rollenkapazitäten (TA-02). */
public interface RoleCapacityRepository extends JpaRepository<RoleCapacity, Long> {

    List<RoleCapacity> findByRoleOrderByWeek(Role role);
}
