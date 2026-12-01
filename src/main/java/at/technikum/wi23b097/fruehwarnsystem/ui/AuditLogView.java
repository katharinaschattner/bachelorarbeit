package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.audit.AuditFilter;
import at.technikum.wi23b097.fruehwarnsystem.audit.AuditService;
import at.technikum.wi23b097.fruehwarnsystem.domain.AuditEntry;
import at.technikum.wi23b097.fruehwarnsystem.domain.Project;
import at.technikum.wi23b097.fruehwarnsystem.domain.ProjectRepository;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Ansicht „Audit-Log“: chronologische, nur lesbare Liste aller Einträge, neueste zuerst.
 * <p>
 * Umsetzung TA-06 (teilw.): Zeit, Art, Objekt, Rolle und Details; filterbar nach Art und Projekt. Es gibt keine
 * Möglichkeit, Einträge zu ändern oder zu löschen.
 */
@Route(value = "audit-log", layout = MainLayout.class)
@PageTitle("Audit-Log – Frühwarnsystem")
public class AuditLogView extends VerticalLayout {

    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss", Locale.GERMANY).withZone(ZoneId.systemDefault());

    private final AuditService service;
    private final Select<AuditEntry.Category> categoryFilter = new Select<>();
    private final ComboBox<Project> projectFilter = new ComboBox<>("Projekt");
    private final Grid<AuditEntry> grid = new Grid<>();
    private final Span count = new Span();

    public AuditLogView(AuditService service, ProjectRepository projectRepository) {
        this.service = service;
        add(new H2("Audit-Log"), new Paragraph("Alle Importe, Modell- und Konfigurationsversionen, Bewertungen, "
                + "erzeugten Alerts und Nutzeraktionen in zeitlicher Reihenfolge, neueste zuerst. Einträge können "
                + "nicht geändert oder gelöscht werden. Bei Nutzeraktionen wird nur die Rolle gespeichert."));

        categoryFilter.setLabel("Art");
        categoryFilter.setItems(AuditEntry.Category.values());
        categoryFilter.setItemLabelGenerator(category -> category == null ? "alle" : category.getLabel());
        categoryFilter.setEmptySelectionAllowed(true);
        categoryFilter.setEmptySelectionCaption("alle");
        categoryFilter.addValueChangeListener(event -> refresh());
        List<Project> projects = projectRepository.findAll().stream()
                .sorted(Comparator.comparing(Project::getId)).toList();
        projectFilter.setItems(projects);
        projectFilter.setItemLabelGenerator(project -> project.getName().contains(project.getId())
                ? project.getName() : project.getName() + " (" + project.getId() + ")");
        projectFilter.setClearButtonVisible(true);
        projectFilter.setPlaceholder("alle");
        projectFilter.setWidth("16rem");
        projectFilter.addValueChangeListener(event -> refresh());
        add(new HorizontalLayout(categoryFilter, projectFilter), count, grid);

        grid.addColumn(entry -> TIMESTAMP.format(entry.getTimestamp())).setHeader("Zeit").setWidth("11rem").setFlexGrow(0);
        grid.addColumn(entry -> entry.getCategory().getLabel()).setHeader("Art").setWidth("9rem").setFlexGrow(0);
        grid.addColumn(entry -> orDash(entry.getObjectRef())).setHeader("Objekt").setWidth("16rem").setFlexGrow(0);
        grid.addColumn(entry -> entry.getActorRole() == null ? "System" : entry.getActorRole().getLabel())
                .setHeader("Rolle").setWidth("9rem").setFlexGrow(0);
        grid.addColumn(AuditEntry::getMessage).setHeader("Details").setFlexGrow(1);
        grid.addThemeVariants(GridVariant.LUMO_WRAP_CELL_CONTENT, GridVariant.LUMO_COMPACT);
        grid.setHeight("70vh");
        refresh();
    }

    private void refresh() {
        Project project = projectFilter.getValue();
        List<AuditEntry> entries = service.list(new AuditFilter(categoryFilter.getValue(),
                project == null ? null : project.getId()));
        grid.setItems(entries);
        count.setText(entries.size() + " Einträge");
    }

    private static String orDash(String value) {
        return value == null ? "–" : value;
    }
}
