package ai.motoria.highend.service;

import ai.motoria.common.port.ListingSegmentPort;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.highend.domain.AdvisorRequest;
import ai.motoria.highend.domain.AdvisorRequestKind;
import ai.motoria.highend.domain.Reservation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Inbox notices (and e-mail, if the person keeps them on) of «Gama alta y colección» (add-gama-alta-coleccion):
 * the deposit was paid (seller and buyer), the backoffice decided the deposit (refunded or applied; buyer and seller)
 * and a buyer asked an advisor (the configured advisors and an acknowledgement to the buyer). Texts in Spanish, «usted»,
 * plain text; the advisor notice never carries the buyer's message, only the listing and the kind of request.
 */
@ApplicationScoped
public class HighEndNotifier {

    static final ZoneId COSTA_RICA = ZoneId.of("America/Costa_Rica");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(COSTA_RICA);

    @Inject
    NotificationPort notificationPort;

    /** Backoffice users told of a new advisor request; invalid ids are skipped. Empty: only the backoffice tray. */
    @ConfigProperty(name = "motoria.high-end.advisor.notify-user-ids")
    Optional<List<String>> advisorUserIds;

    public void depositPaid(Reservation reservation, Optional<ListingSegmentPort.Facts> facts) {
        String name = name(facts);
        String until = reservation.getReservedUntil() == null ? null : DAY.format(reservation.getReservedUntil());
        String deposit = money(reservation.getAmount(), reservation.getCurrency());
        notify(reservation.getSellerId(), NotificationType.HIGH_END_RESERVATION, "Su vehículo quedó reservado",
                "Un comprador verificado pagó el depósito de reserva (" + deposit + ") de " + name + "."
                        + (until == null ? "" : " El anuncio aparece como «Reservado» hasta el " + until + ".")
                        + " Motoria le avisará qué se decide con el depósito.",
                "/my-listings/" + reservation.getListingId() + "/gama-alta");
        notify(reservation.getBuyerId(), NotificationType.HIGH_END_RESERVATION, "Su reserva está confirmada",
                "Recibimos su depósito de " + deposit + " por " + name + "."
                        + (until == null ? "" : " El vehículo queda reservado para usted hasta el " + until + ".")
                        + " Si el vehículo no coincide con el informe del especialista, le devolvemos el depósito.",
                "/listings/" + reservation.getListingId());
    }

    public void depositDecided(Reservation reservation, boolean refunded, Optional<ListingSegmentPort.Facts> facts) {
        String name = name(facts);
        String deposit = money(reservation.getAmount(), reservation.getCurrency());
        if (refunded) {
            notify(reservation.getBuyerId(), NotificationType.HIGH_END_DEPOSIT_DECISION,
                    "Le devolvemos su depósito de reserva",
                    "Motoria ordenó la devolución de su depósito de " + deposit + " por " + name
                            + ". El reintegro llega por el mismo medio de pago; según su banco puede tardar unos días.",
                    "/listings/" + reservation.getListingId());
            notify(reservation.getSellerId(), NotificationType.HIGH_END_DEPOSIT_DECISION,
                    "La reserva de su vehículo terminó",
                    "El depósito de reserva de " + name + " se devolvió al comprador. Su anuncio ya no aparece como reservado.",
                    "/my-listings/" + reservation.getListingId() + "/gama-alta");
        } else {
            notify(reservation.getBuyerId(), NotificationType.HIGH_END_DEPOSIT_DECISION,
                    "Su depósito se aplicó a la compra",
                    "Su depósito de " + deposit + " se aplicó a la compra de " + name + ". Siga con el vendedor y el notario.",
                    "/listings/" + reservation.getListingId());
            notify(reservation.getSellerId(), NotificationType.HIGH_END_DEPOSIT_DECISION,
                    "El depósito se aplicó a la compra",
                    "El depósito de reserva (" + deposit + ") de " + name + " se aplicó a la compra.",
                    "/my-listings/" + reservation.getListingId() + "/gama-alta");
        }
    }

    public void advisorRequested(AdvisorRequest request, Optional<ListingSegmentPort.Facts> facts) {
        String name = name(facts);
        String code = facts.map(ListingSegmentPort.Facts::publicCode).filter(value -> !value.isBlank())
                .map(value -> " (" + value + ")").orElse("");
        String kind = request.getKind() == AdvisorRequestKind.PRICE ? "Solicitud de precio" : "Solicitud de asesor";
        for (UUID advisor : advisorUserIds()) {
            notify(advisor, NotificationType.HIGH_END_ADVISOR_REQUEST, kind + ": " + name,
                    "Un comprador pidió que un asesor lo contacte por " + name + code
                            + ". Atiéndala en el backoffice, sección Gama alta y colección.",
                    null);
        }
        notify(request.getBuyerId(), NotificationType.HIGH_END_ADVISOR_REQUEST, "Recibimos su solicitud",
                "Un asesor de Motoria le contactará pronto por " + name + ". No comparta datos de pago por chat.",
                "/listings/" + request.getListingId());
    }

    List<UUID> advisorUserIds() {
        return advisorUserIds == null ? List.of() : advisorUserIds.orElse(List.of()).stream()
                .map(String::strip)
                .filter(value -> value.matches("^[0-9a-fA-F-]{36}$"))
                .map(UUID::fromString)
                .toList();
    }

    private void notify(UUID userId, NotificationType type, String title, String body, String link) {
        if (userId != null) {
            notificationPort.notify(userId, type, cut(title, 160), cut(body, 600), link);
        }
    }

    static String name(Optional<ListingSegmentPort.Facts> facts) {
        String name = facts.map(ListingSegmentPort.Facts::displayName).filter(value -> !value.isBlank()).orElse(null);
        return name == null ? "su vehículo de colección" : "«" + name + "»";
    }

    static String money(BigDecimal amount, String currency) {
        if (amount == null) {
            return "";
        }
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("es-CR"));
        symbols.setGroupingSeparator(' ');
        String number = new DecimalFormat("#,##0.##", symbols).format(amount);
        return ("USD".equals(currency) ? "US$" : "CRC".equals(currency) ? "₡" : currency + " ") + number;
    }

    static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}
