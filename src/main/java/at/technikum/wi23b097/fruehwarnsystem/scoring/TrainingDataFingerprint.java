package at.technikum.wi23b097.fruehwarnsystem.scoring;

import at.technikum.wi23b097.fruehwarnsystem.data.CapacityQualityChecker;
import at.technikum.wi23b097.fruehwarnsystem.data.ProjectCsvMapper;
import at.technikum.wi23b097.fruehwarnsystem.data.SnapshotQualityChecker;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * Prüfwert (SHA-256) über die Dateien eines Trainingsdatensatzes.
 * <p>
 * Umsetzung TA-05: Mit der Modellversion gespeichert; weicht er ab, wurden die Trainingsdaten geändert und ein
 * neues Modell wird trainiert.
 */
public final class TrainingDataFingerprint {

    static final List<String> FILES = List.of(ProjectCsvMapper.FILE_NAME, SnapshotQualityChecker.FILE_NAME,
            CapacityQualityChecker.FILE_NAME, "scenarios.csv");

    private TrainingDataFingerprint() {
    }

    public static String of(Path datasetDirectory) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String file : FILES) {
                digest.update(file.getBytes(StandardCharsets.UTF_8));
                digest.update(Files.readAllBytes(datasetDirectory.resolve(file)));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException e) {
            throw new UncheckedIOException("Prüfwert für " + datasetDirectory + " nicht berechenbar", e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 nicht verfügbar", e);
        }
    }
}
