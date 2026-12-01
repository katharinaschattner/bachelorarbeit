package at.technikum.wi23b097.fruehwarnsystem.ui;

import at.technikum.wi23b097.fruehwarnsystem.alert.AlertService;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.shared.Registration;

/**
 * Rahmen der Webanwendung mit Titel und Navigation (Portfolio, Alerts, Konfiguration, Audit-Log).
 * <p>
 * Umsetzung TA-07 (Webanwendung im Browser) und FA-16 (Zähler offener Alerts, aktualisiert nach jeder Navigation und
 * nach jeder Aktion auf einen Alert).
 */
public class MainLayout extends AppLayout implements AfterNavigationObserver {

    private final AlertService alertService;
    private final Span openAlerts = new Span();
    private Registration alertsChanged;

    public MainLayout(AlertService alertService) {
        this.alertService = alertService;
        H1 title = new H1("Frühwarnsystem");
        title.getStyle().set("font-size", "var(--lumo-font-size-l)").set("margin", "0");
        addToNavbar(new DrawerToggle(), title);

        SideNav navigation = new SideNav();
        navigation.addItem(new SideNavItem("Portfolio", PortfolioView.class, VaadinIcon.TABLE.create()));
        SideNavItem alerts = new SideNavItem("Alerts", AlertsView.class, VaadinIcon.BELL.create());
        openAlerts.addClassNames("level-chip", "level-none");
        alerts.setSuffixComponent(openAlerts);
        navigation.addItem(alerts);
        navigation.addItem(new SideNavItem("Konfiguration", ConfigurationView.class, VaadinIcon.COG.create()));
        navigation.addItem(new SideNavItem("Audit-Log", AuditLogView.class, VaadinIcon.LIST.create()));
        addToDrawer(navigation);
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        alertsChanged = ComponentUtil.addListener(attachEvent.getUI(), AlertsChangedEvent.class,
                event -> updateOpenAlerts());
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        alertsChanged.remove();
        super.onDetach(detachEvent);
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        updateOpenAlerts();
    }

    private void updateOpenAlerts() {
        long open = alertService.countOpen();
        openAlerts.setText(open + " offen");
        openAlerts.getElement().setAttribute("aria-label", open + " offene Alerts");
    }
}
