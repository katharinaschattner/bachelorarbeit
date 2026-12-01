package at.technikum.wi23b097.fruehwarnsystem.alert;

import at.technikum.wi23b097.fruehwarnsystem.domain.ActorRole;
import at.technikum.wi23b097.fruehwarnsystem.domain.Alert;
import at.technikum.wi23b097.fruehwarnsystem.domain.AlertEvent;
import at.technikum.wi23b097.fruehwarnsystem.domain.WarningLevel;

import java.time.Instant;
import java.util.List;

/**
 * Ein Alert in fachlicher Darstellung mit Verlauf.
 * <p>
 * Umsetzung FA-16 und TA-06 (Verlauf der Entscheidungen und Kommentare je Alert).
 *
 * @param weekLabel   Kalenderwoche, z. B. „KW 14/2026“
 * @param events      Verlauf (Statusänderungen und Kommentare), älteste zuerst
 */
public record AlertRow(Long alertId, String projectId, String projectName, int week, String weekLabel,
                       WarningLevel level, WarningLevel previousLevel, double score, boolean uncertain,
                       Alert.Status status, String decisionReason, ActorRole decidedByRole, Instant decidedAt,
                       Alert.Origin origin, List<AlertEvent> events) {
}
