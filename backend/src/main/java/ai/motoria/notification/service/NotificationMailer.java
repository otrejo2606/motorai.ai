package ai.motoria.notification.service;

import java.time.Duration;
import io.smallrye.mutiny.Uni;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.notification.repository.NotificationPreferenceRepository;
import io.quarkus.logging.Log;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.reactive.ReactiveMailer;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Map;
import java.util.Optional;

/**
 * E-mail copy of a notification (add-captacion-mercado D2), sent only after the transaction that created it commits.
 * Fixed template, every value escaped, links always to the portal. Without SMTP the mailer is in mock mode (it only
 * logs that a message would be sent, never the address).
 */
@ApplicationScoped
public class NotificationMailer {

    @Inject
    ReactiveMailer mailer;

    @Inject
    UserContactPort userContactPort;

    @Inject
    NotificationPreferenceRepository preferenceRepository;

    @ConfigProperty(name = "motoria.notification.email.enabled", defaultValue = "true")
    boolean enabled;

    @ConfigProperty(name = "motoria.notification.email.retries", defaultValue = "3")
    int retries = 3;

    @ConfigProperty(name = "motoria.notification.email.retry-initial-wait", defaultValue = "PT5S")
    Duration retryInitialWait = Duration.ofSeconds(5);

    @ConfigProperty(name = "motoria.notification.email.retry-max-wait", defaultValue = "PT2M")
    Duration retryMaxWait = Duration.ofMinutes(2);

    @ConfigProperty(name = "motoria.notification.portal-base-url", defaultValue = "http://localhost:5173")
    String portalBaseUrl;

    void onCreated(@Observes(during = TransactionPhase.AFTER_SUCCESS) NotificationInbox.NotificationCreated created) {
        if (!enabled) {
            return;
        }
        try {
            Optional<String> address = QuarkusTransaction.requiringNew().call(() ->
                    preferenceRepository.emailEnabled(created.userId())
                            ? userContactPort.findContact(created.userId()).map(UserContactSnapshot::email)
                            : Optional.<String>empty());
            // Audit finding 19: a send that fails (SMTP down for a moment, connection reset) is tried again with a
            // growing wait before giving up; the message is built again on each attempt.
            address.filter(value -> value != null && value.contains("@")).ifPresent(to -> withRetries(Uni.createFrom()
                    .deferred(() -> mailer.send(Mail.withHtml(to, "Motoria · " + created.title(), html(created))
                            .setText(text(created)))))
                    .subscribe().with(
                            ignored -> Log.infov("notification.email.sent notification={0}", created.notificationId()),
                            failure -> Log.warnv("notification.email.failed notification={0}: {1}",
                                    created.notificationId(), failure.getClass().getSimpleName())));
        } catch (RuntimeException exception) {
            // The inbox entry exists; a failed e-mail never breaks the action that triggered it.
            Log.warnv("notification.email.failed notification={0}: {1}", created.notificationId(),
                    exception.getClass().getSimpleName());
        }
    }

    /**
     * Up to {@code motoria.notification.email.retries} more attempts, waiting from {@code retry-initial-wait} up to
     * {@code retry-max-wait} between them. In memory: a restart during the wait loses that e-mail (the notification
     * stays in the inbox of the portal, which is the record).
     */
    <T> Uni<T> withRetries(Uni<T> send) {
        if (retries <= 0) {
            return send;
        }
        return send.onFailure().invoke(failure -> Log.debugv("notification.email.retry error={0}",
                        failure.getClass().getSimpleName()))
                .onFailure().retry().withBackOff(retryInitialWait, retryMaxWait).atMost(retries);
    }

    String text(NotificationInbox.NotificationCreated created) {
        StringBuilder text = new StringBuilder(created.title()).append("\n\n").append(created.body()).append("\n");
        if (created.link() != null) {
            text.append("\n").append(absolute(created.link())).append("\n");
        }
        for (Map.Entry<String, String> extra : created.emailLinks().entrySet()) {
            text.append("\n").append(extra.getKey()).append(": ").append(absolute(extra.getValue())).append("\n");
        }
        return text.append("\n— Motoria").toString();
    }

    String html(NotificationInbox.NotificationCreated created) {
        StringBuilder html = new StringBuilder(1024)
                .append("<div style=\"font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#0f172a\">")
                .append("<p style=\"font-weight:bold;font-size:20px;color:#2f4bff\">Motoria</p>")
                .append("<h2 style=\"font-size:18px\">").append(escape(created.title())).append("</h2>")
                .append("<p style=\"white-space:pre-line;line-height:1.5\">").append(escape(created.body())).append("</p>");
        if (created.link() != null) {
            html.append(button("Abrir en Motoria", created.link(), "#2f4bff"));
        }
        for (Map.Entry<String, String> extra : created.emailLinks().entrySet()) {
            html.append(button(extra.getKey(), extra.getValue(), "#475569"));
        }
        return html.append("<p style=\"font-size:12px;color:#64748b;margin-top:24px\">Recibe este correo porque tiene ")
                .append("una cuenta en Motoria. Puede apagar los correos en Notificaciones.</p></div>").toString();
    }

    private String button(String label, String path, String color) {
        String safe = ai.motoria.notification.domain.Notification.safeLink(path);
        if (safe == null) {
            return "";
        }
        return "<p><a href=\"" + escape(absolute(safe)) + "\" style=\"display:inline-block;padding:10px 18px;"
                + "border-radius:10px;background:" + color + ";color:#fff;text-decoration:none\">" + escape(label)
                + "</a></p>";
    }

    private String absolute(String path) {
        String base = portalBaseUrl.endsWith("/") ? portalBaseUrl.substring(0, portalBaseUrl.length() - 1) : portalBaseUrl;
        return base + path;
    }

    static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
