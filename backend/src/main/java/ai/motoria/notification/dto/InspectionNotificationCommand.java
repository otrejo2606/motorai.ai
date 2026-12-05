package ai.motoria.notification.dto;

import ai.motoria.common.event.EventType;

import java.util.UUID;

/**
 * F2 events that notify people: appointment confirmation, analyst tray, decision, certificate change and partner
 * quality alert. {@code subjectId} is the inspection, the listing or the partner, depending on the event.
 */
public record InspectionNotificationCommand(
        EventType eventType,
        UUID correlationId,
        UUID subjectId) {
}
