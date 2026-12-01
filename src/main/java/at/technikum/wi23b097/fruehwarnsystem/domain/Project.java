package at.technikum.wi23b097.fruehwarnsystem.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.time.LocalDate;

/**
 * Stammdaten eines Projekts (Konzept Abschnitt 3).
 * <p>
 * Umsetzung TA-02: Teil des einheitlichen Datenmodells. Kunden sind fiktiv (TA-10). Die manuelle Einschätzung aus
 * dem Risikoregister wird je Woche im {@link WeeklySnapshot} geführt.
 */
@Entity
public class Project {

    @Id
    private String id;

    private String name;

    private String client;

    private LocalDate startDate;

    private LocalDate plannedEndDate;

    /** Budget in EUR. */
    private double budget;

    /** Geplanter Gesamtaufwand in Stunden (optional). */
    private Double plannedEffortHours;

    protected Project() {
    }

    public Project(String id, String name, String client, LocalDate startDate, LocalDate plannedEndDate,
                   double budget, Double plannedEffortHours) {
        this.id = id;
        this.name = name;
        this.client = client;
        this.startDate = startDate;
        this.plannedEndDate = plannedEndDate;
        this.budget = budget;
        this.plannedEffortHours = plannedEffortHours;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getClient() {
        return client;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getPlannedEndDate() {
        return plannedEndDate;
    }

    public double getBudget() {
        return budget;
    }

    public Double getPlannedEffortHours() {
        return plannedEffortHours;
    }
}
