package ai.motoria.omniabrain.integration;

import java.util.Map;

/**
 * Demo only: a webhook the simulator will emit once the current transaction commits, exactly as OmniaBrain would send
 * it (signed, through the real endpoint logic).
 */
public record SimulatedWebhook(String type, Map<String, Object> data) {
}
