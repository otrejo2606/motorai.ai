package ai.motoria.notification.service;

import ai.motoria.common.port.ExternalInvitationPort;
import io.quarkus.logging.Log;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.reactive.ReactiveMailer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.regex.Pattern;

/**
 * E-mail to a person without an account (add-tramite-notarial-externo): the invitation to enter the notarial file of
 * their transfer. Fixed template, every value escaped, the link always to the portal. It leaves only after the
 * transaction that created the invitation commits; without SMTP the mailer is in mock mode. Neither the address nor
 * the link (it carries the one-time token) is ever logged.
 */
@ApplicationScoped
public class InvitationMailer implements ExternalInvitationPort {

    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final Pattern PATH = Pattern.compile("/[A-Za-z0-9/_-]*(#[A-Za-z0-9_-]+)?");

    @Inject
    ReactiveMailer mailer;

    @Inject
    Event<Invitation> invitations;

    @ConfigProperty(name = "motoria.notification.email.enabled", defaultValue = "true")
    boolean enabled;

    @ConfigProperty(name = "motoria.notification.portal-base-url", defaultValue = "http://localhost:5173")
    String portalBaseUrl;

    record Invitation(String email, String title, String body, String linkLabel, String linkPath) {
    }

    @Override
    public boolean sendEmail(String email, String title, String body, String linkLabel, String linkPath) {
        if (!enabled || email == null || !EMAIL.matcher(email).matches() || linkPath == null
                || !PATH.matcher(linkPath).matches()) {
            return false;
        }
        invitations.fire(new Invitation(email, title, body, linkLabel, linkPath));
        return true;
    }

    void onInvited(@Observes(during = TransactionPhase.AFTER_SUCCESS) Invitation invitation) {
        try {
            mailer.send(Mail.withHtml(invitation.email(), "Motoria · " + invitation.title(), html(invitation))
                            .setText(text(invitation)))
                    .subscribe().with(
                            ignored -> Log.info("invitation.email.sent"),
                            failure -> Log.warnv("invitation.email.failed: {0}", failure.getClass().getSimpleName()));
        } catch (RuntimeException exception) {
            // The invitation exists and the notary can send a new link: a failed e-mail never breaks the action.
            Log.warnv("invitation.email.failed: {0}", exception.getClass().getSimpleName());
        }
    }

    String text(Invitation invitation) {
        return invitation.title() + "\n\n" + invitation.body() + "\n\n" + invitation.linkLabel() + ": "
                + absolute(invitation.linkPath()) + "\n\n— Motoria";
    }

    String html(Invitation invitation) {
        return "<div style=\"font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#0f172a\">"
                + "<p style=\"font-weight:bold;font-size:20px;color:#2f4bff\">Motoria</p>"
                + "<h2 style=\"font-size:18px\">" + NotificationMailer.escape(invitation.title()) + "</h2>"
                + "<p style=\"white-space:pre-line;line-height:1.5\">" + NotificationMailer.escape(invitation.body())
                + "</p><p><a href=\"" + NotificationMailer.escape(absolute(invitation.linkPath()))
                + "\" style=\"display:inline-block;padding:10px 18px;border-radius:10px;background:#2f4bff;"
                + "color:#fff;text-decoration:none\">" + NotificationMailer.escape(invitation.linkLabel()) + "</a></p>"
                + "<p style=\"font-size:12px;color:#64748b;margin-top:24px\">Recibe este correo porque una notaría "
                + "indicó esta dirección para un trámite de traspaso. Si no lo esperaba, puede ignorarlo: el enlace "
                + "vence solo y nadie entra al expediente sin él.</p></div>";
    }

    private String absolute(String path) {
        String base = portalBaseUrl.endsWith("/") ? portalBaseUrl.substring(0, portalBaseUrl.length() - 1) : portalBaseUrl;
        return base + path;
    }
}
