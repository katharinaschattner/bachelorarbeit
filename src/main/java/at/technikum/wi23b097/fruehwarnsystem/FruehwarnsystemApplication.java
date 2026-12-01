package at.technikum.wi23b097.fruehwarnsystem;

import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.theme.lumo.Lumo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.util.Arrays;

/**
 * Einstiegspunkt der Webanwendung „Frühwarnsystem“.
 * <p>
 * Umsetzung TA-07: Die Anwendung läuft als Spring-Boot-Webanwendung mit Vaadin Flow im Browser
 * (Standard: http://localhost:8080). Seit Vaadin 25 wird das Lumo-Theme als Stylesheet an der
 * App-Shell eingebunden.
 * <p>
 * Evaluationsmodus (TA-11): Mit {@code --app.evaluation.run=true} wird das Profil {@code evaluation} aktiviert
 * ({@code application-evaluation.properties}: ohne Webserver, eigene Datenbank im Arbeitsspeicher). Die Anwendung
 * führt die Evaluation aus und beendet sich danach.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@Push
@StyleSheet(Lumo.STYLESHEET)
@StyleSheet("fruehwarnsystem.css")
public class FruehwarnsystemApplication implements AppShellConfigurator {

    static final String EVALUATION_PROFILE = "evaluation";

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(FruehwarnsystemApplication.class);
        if (evaluationRequested(args)) {
            application.setAdditionalProfiles(EVALUATION_PROFILE);
            System.exit(SpringApplication.exit(application.run(args)));
        }
        application.run(args);
    }

    /** {@code true}, wenn die Evaluation als Startparameter angefordert ist. */
    static boolean evaluationRequested(String[] args) {
        return Arrays.asList(args).contains("--app.evaluation.run=true");
    }

    /** Systemuhr; in Tests austauschbar, damit Zeitstempel (z. B. Importzeitpunkt) prüfbar sind. */
    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }
}
