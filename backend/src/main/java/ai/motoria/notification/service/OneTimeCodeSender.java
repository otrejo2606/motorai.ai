package ai.motoria.notification.service;

import ai.motoria.common.port.OneTimeCodePort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import io.quarkus.logging.Log;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.reactive.ReactiveMailer;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.configuration.ConfigUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * One-time codes (add-modulo-notarios D2). E-mail goes through the mailer, outside the inbox (a code must not stay in
 * the notifications). SMS and WhatsApp need a provider that Motoria has not contracted yet: until then those channels
 * answer CHANNEL_UNAVAILABLE. For local demos only, {@code motoria.otp.dev-echo=true} (MOTORIA_OTP_DEV_ECHO) prints the
 * code to the development log and treats every channel as sent; it must stay off in production.
 */
@ApplicationScoped
public class OneTimeCodeSender implements OneTimeCodePort {

    private static final String DOT = "•";

    @Inject
    ReactiveMailer mailer;

    @Inject
    UserContactPort userContactPort;

    @ConfigProperty(name = "motoria.otp.dev-echo", defaultValue = "false")
    boolean devEcho;

    @ConfigProperty(name = "motoria.notification.email.enabled", defaultValue = "true")
    boolean emailEnabled;

    /** none until an SMS provider is contracted. */
    @ConfigProperty(name = "motoria.otp.sms.provider", defaultValue = "none")
    String smsProvider;

    /** false until an approved WhatsApp template for codes exists. */
    @ConfigProperty(name = "motoria.otp.whatsapp.enabled", defaultValue = "false")
    boolean whatsappEnabled;

    @Override
    public Delivery send(UUID userId, String channel, String purpose, String code) {
        Optional<UserContactSnapshot> contact = userContactPort.findContact(userId);
        String destination = contact.map(found -> "EMAIL".equals(channel) ? found.email() : found.phone()).orElse(null);
        if (destination == null || destination.isBlank()) {
            return new Delivery(false, null, Delivery.NO_DESTINATION);
        }
        String masked = mask(channel, destination);
        if (devEcho && echoAllowed(LaunchMode.current(), ConfigUtils.getProfiles())) {
            // Local demo only: lets the tester read the code. Ignored in production (no demo profile).
            Log.infov("otp.dev-echo user={0} channel={1} code={2} purpose={3}", userId, channel, code, purpose);
            return new Delivery(true, masked, null);
        }
        if ("EMAIL".equals(channel) && emailEnabled) {
            String text = purpose + "\n\nSu código es: " + code + "\n\nVence en 10 minutos. Nadie de Motoria ni de la "
                    + "notaría le pedirá este código por teléfono.\n\n— Motoria";
            mailer.send(Mail.withText(destination, "Motoria · Código de verificación", text))
                    .subscribe().with(
                            ignored -> Log.infov("otp.email.sent user={0}", userId),
                            failure -> Log.warnv("otp.email.failed user={0}: {1}", userId,
                                    failure.getClass().getSimpleName()));
            return new Delivery(true, masked, null);
        }
        if ("SMS".equals(channel) && !"none".equals(smsProvider) || "WHATSAPP".equals(channel) && whatsappEnabled) {
            // A provider adapter goes here when contracted (D2: pending). Until then the channel is unavailable.
            Log.warnv("otp.channel.not-implemented channel={0}", channel);
        }
        return new Delivery(false, masked, Delivery.CHANNEL_UNAVAILABLE);
    }

    /** The echo is honoured in dev and test, and in a production build only with the demo profile. */
    static boolean echoAllowed(LaunchMode mode, List<String> profiles) {
        return mode != LaunchMode.NORMAL || profiles.contains("demo");
    }

    @Override
    public String maskedDestination(UUID userId, String channel) {
        return userContactPort.findContact(userId)
                .map(found -> "EMAIL".equals(channel) ? found.email() : found.phone())
                .filter(value -> !value.isBlank())
                .map(value -> mask(channel, value))
                .orElse(null);
    }

    static String mask(String channel, String destination) {
        if ("EMAIL".equals(channel)) {
            int at = destination.indexOf('@');
            if (at <= 0) {
                return DOT.repeat(3);
            }
            return destination.charAt(0) + DOT.repeat(3) + destination.substring(at);
        }
        String digits = destination.replaceAll("\\D", "");
        String last = digits.length() <= 4 ? digits : digits.substring(digits.length() - 4);
        return DOT.repeat(3) + " " + DOT.repeat(3) + " " + last;
    }
}
