package at.technikum.wi23b097.fruehwarnsystem.evaluation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Git-Commit des Arbeitsstands für die Metadaten der Evaluationsausgabe (TA-05, TA-11: Nachvollziehbarkeit).
 */
final class GitInfo {

    private GitInfo() {
    }

    /** Commit-Hash, ggf. mit Hinweis auf nicht committete Änderungen; „unbekannt“, wenn Git nicht verfügbar ist. */
    static String describe() {
        String hash = run("git", "rev-parse", "HEAD");
        if (hash == null || hash.isBlank()) {
            return "unbekannt";
        }
        String status = run("git", "status", "--porcelain");
        return hash.strip() + (status != null && !status.isBlank() ? " (mit nicht committeten Aenderungen)" : "");
    }

    private static String run(String... command) {
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(10, TimeUnit.SECONDS) || process.exitValue() != 0) {
                return null;
            }
            return output;
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}
