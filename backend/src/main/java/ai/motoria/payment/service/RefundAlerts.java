package ai.motoria.payment.service;

import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Tells the staff of Motoria, in their inbox, that a refund ran out of attempts and needs a person. The roles live in
 * the identity provider and no module can list «the ADMIN and BACKOFFICE users», so the recipients are configured by
 * user id ({@code motoria.payment.refund.exhausted-notify-user-ids}), like the advisors of «Gama alta» and the
 * operators of the WhatsApp handoff. Without recipients there is only the ERROR log. The notice never carries data of
 * the payer or of the provider.
 */
@ApplicationScoped
public class RefundAlerts {

    @Inject
    NotificationPort notifications;

    @ConfigProperty(name = "motoria.payment.refund.exhausted-notify-user-ids")
    Optional<List<String>> notifyUserIds;

    /** Its own transaction: the dispatcher runs outside any, right after the commit that decided the refund. */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void exhausted(UUID chargeId, int attempts, BigDecimal amount, String currency) {
        for (UUID userId : recipients()) {
            notifications.notify(userId, NotificationType.PAYMENT_REFUND_ALERT,
                    "Devolución sin completar: requiere su atención",
                    "El proveedor de pagos no aceptó la devolución de " + amount.toPlainString() + " " + currency
                            + " del cobro " + chargeId + " después de " + attempts + " intentos. Ya no se reintenta"
                            + " automáticamente: revise el cobro y, si corresponde, solicite la devolución de nuevo.",
                    "/payments");
        }
    }

    List<UUID> recipients() {
        return notifyUserIds == null ? List.of() : notifyUserIds.orElse(List.of()).stream()
                .map(String::strip)
                .filter(value -> value.matches("^[0-9a-fA-F-]{36}$"))
                .map(RefundAlerts::uuid)
                .flatMap(Optional::stream)
                .distinct()
                .toList();
    }

    private static Optional<UUID> uuid(String value) {
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException exception) {
            Log.warnv("payment.refund.alert_recipient_invalid");
            return Optional.empty();
        }
    }
}
