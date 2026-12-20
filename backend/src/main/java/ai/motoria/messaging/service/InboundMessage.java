package ai.motoria.messaging.service;

import java.time.Instant;

/**
 * A message of a customer, from the webhook of Meta or from the simulator.
 *
 * @param type Meta's type ("text", "button", "interactive", "image"...)
 * @param text readable text, or null for media
 */
public record InboundMessage(String waMessageId, String from, String profileName, String type, String text,
                             Instant at) {
}
