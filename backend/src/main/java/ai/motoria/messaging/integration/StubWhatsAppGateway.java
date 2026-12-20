package ai.motoria.messaging.integration;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Simulator of the channel (motoria.whatsapp.gateway=stub): never calls the network, keeps the last outbound messages
 * in memory (the conversation in the database is the real record) and answers with a fake Meta id.
 */
@ApplicationScoped
@Typed(StubWhatsAppGateway.class)
public class StubWhatsAppGateway implements WhatsAppGateway {

    public static final String NAME = "stub";
    static final int KEEP = 500;

    private final ConcurrentLinkedDeque<Sent> sent = new ConcurrentLinkedDeque<>();

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean configured() {
        return true;
    }

    @Override
    public SendResult sendText(String to, String body) {
        return keep(new Sent(to, "text", body, null, List.of(), Instant.now()));
    }

    @Override
    public SendResult sendTemplate(String to, TemplateMessage template) {
        return keep(new Sent(to, "template", null, template.name(), List.copyOf(template.bodyParameters()),
                Instant.now()));
    }

    public List<Sent> sent() {
        return new ArrayList<>(sent);
    }

    public void clear() {
        sent.clear();
    }

    private SendResult keep(Sent message) {
        sent.addLast(message);
        while (sent.size() > KEEP) {
            sent.pollFirst();
        }
        return new SendResult("wamid.stub-" + UUID.randomUUID());
    }

    public record Sent(String to, String kind, String body, String template, List<String> parameters, Instant at) {
    }
}
