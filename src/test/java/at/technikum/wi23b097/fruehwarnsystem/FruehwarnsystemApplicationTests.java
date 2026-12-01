package at.technikum.wi23b097.fruehwarnsystem;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Prüft, dass der Spring-Kontext (Web, Vaadin, JPA, H2) fehlerfrei startet (TA-07).
 * Für Tests wird eine In-Memory-Datenbank verwendet, damit ./data unberührt bleibt.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:testdb")
class FruehwarnsystemApplicationTests {

    @Test
    void contextLoads() {
    }
}
