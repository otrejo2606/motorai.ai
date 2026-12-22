package ai.motoria.listing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.SoldVia;
import ai.motoria.listing.dto.ListingLifecycleViews.AvailabilityLink;
import ai.motoria.listing.dto.ListingResponse;
import ai.motoria.listing.event.ListingEventProducer;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.exception.ListingInvalidStateException;
import ai.motoria.listing.mapper.ListingMapper;
import ai.motoria.listing.repository.FavoriteRepository;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.UUID;

/**
 * Valid until sold (add-captacion-mercado D1) and price changes of a published listing (D3): the seller confirms it is
 * still for sale, reactivates a paused listing, marks it sold saying how, or changes its price; the people who saved
 * it hear about a drop at most once a day.
 */
@ApplicationScoped
public class ListingAvailabilityService {

    static final Duration PRICE_DROP_NOTICE_GAP = Duration.ofHours(24);

    @Inject
    ListingPriceNormalizer priceNormalizer;

    @Inject
    ListingAccess listingAccess;

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingMapper listingMapper;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Inject
    ListingVehicleViews listingVehicleViews;

    @Inject
    ListingEventProducer listingEventProducer;

    @Inject
    FavoriteRepository favoriteRepository;

    @Inject
    NotificationPort notificationPort;

    @Inject
    AvailabilityTokens availabilityTokens;

    @Audited
    @Transactional
    public ListingResponse confirm(UUID listingId) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        confirm(listing, Instant.now());
        return view(listing);
    }

    @Audited
    @Transactional
    public ListingResponse reactivate(UUID listingId) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        if (listing.getStatus() != ListingStatus.PAUSED) {
            throw new BusinessRuleException(ListingErrorCodes.LISTING_NOT_PAUSED, "Only a paused listing can be reactivated");
        }
        listing.reactivate(Instant.now());
        listingEventProducer.listingUpdated(listing);
        return view(listing);
    }

    @Audited
    @Transactional
    public ListingResponse markSold(UUID listingId, SoldVia via) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        sold(listing, via, Instant.now());
        return view(listing);
    }

    @Audited
    @Transactional
    public ListingResponse changePrice(UUID listingId, BigDecimal newPrice) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        Instant now = Instant.now();
        BigDecimal oldPrice = listing.getPrice();
        Instant lastDrop = listing.getPriceDroppedAt();
        boolean dropped;
        try {
            dropped = listing.changePublishedPrice(newPrice, now);
            if (priceNormalizer != null) {
                priceNormalizer.normalize(listing);
            }
        } catch (IllegalStateException exception) {
            throw new ListingInvalidStateException(exception.getMessage());
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(ListingErrorCodes.LISTING_PRICE_UNCHANGED, exception.getMessage());
        }
        listingEventProducer.listingUpdated(listing);
        boolean noticeDue = lastDrop == null || lastDrop.isBefore(now.minus(PRICE_DROP_NOTICE_GAP));
        if (dropped && noticeDue && listing.getStatus() == ListingStatus.PUBLISHED) {
            notifyPriceDrop(listing, oldPrice);
        }
        return view(listing);
    }

    /** GET of the one-click link: shows what it would do and changes nothing (a mail scanner may open it). */
    @Transactional
    public AvailabilityLink describe(String token) {
        AvailabilityTokens.Claims claims = availabilityTokens.verify(token, Instant.now());
        Listing listing = findForToken(claims);
        return new AvailabilityLink(listing.getId(), listing.getTitle(), listing.getPrice(), listing.getCurrency(),
                listing.getStatus(), claims.action(), claims.expiresAt());
    }

    /** POST of the one-click link: the person confirmed on the page. Repeating it is harmless. */
    @Audited
    @Transactional
    public AvailabilityLink apply(String token, SoldVia via) {
        Instant now = Instant.now();
        AvailabilityTokens.Claims claims = availabilityTokens.verify(token, now);
        Listing listing = findForToken(claims);
        if (claims.action() == AvailabilityTokens.Action.CONFIRM) {
            if (listing.getStatus() == ListingStatus.PUBLISHED || listing.getStatus() == ListingStatus.PAUSED) {
                confirm(listing, now);
            }
        } else if (listing.getStatus() == ListingStatus.PUBLISHED || listing.getStatus() == ListingStatus.PAUSED) {
            sold(listing, via, now);
        }
        return new AvailabilityLink(listing.getId(), listing.getTitle(), listing.getPrice(), listing.getCurrency(),
                listing.getStatus(), claims.action(), claims.expiresAt());
    }

    // ---------- used by the reminder job ----------

    /** Sends the next reminder; runs in its own transaction for one listing. */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public boolean remind(UUID listingId, Instant now) {
        Listing listing = listingRepository.findById(listingId);
        if (listing == null || listing.getStatus() != ListingStatus.PUBLISHED) {
            return false;
        }
        listing.availabilityReminderSent(now);
        String confirm = "/availability/" + availabilityTokens.issue(listingId, AvailabilityTokens.Action.CONFIRM, now);
        String sold = "/availability/" + availabilityTokens.issue(listingId, AvailabilityTokens.Action.SOLD, now);
        LinkedHashMap<String, String> emailLinks = new LinkedHashMap<>();
        emailLinks.put("Sí, sigue disponible", confirm);
        emailLinks.put("Ya lo vendí", sold);
        notificationPort.notify(listing.getSellerId(), NotificationType.AVAILABILITY_CHECK,
                "¿Su " + shortTitle(listing) + " sigue disponible?",
                "Confirme con un clic para que su anuncio siga visible. Si ya lo vendió, cuéntenos y lo cerramos. "
                        + "Si no responde, lo pausamos (no se borra) y lo reactiva cuando quiera.",
                confirm, emailLinks);
        return true;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public boolean pause(UUID listingId, Instant now) {
        Listing listing = listingRepository.findById(listingId);
        if (listing == null || listing.getStatus() != ListingStatus.PUBLISHED) {
            return false;
        }
        listing.pauseForSilence(now);
        listingEventProducer.listingUpdated(listing);
        notificationPort.notify(listing.getSellerId(), NotificationType.LISTING_PAUSED,
                "Pausamos su anuncio " + shortTitle(listing),
                "No recibimos respuesta a los recordatorios, así que lo ocultamos de la búsqueda. No se borró nada: "
                        + "reactívelo con un clic si todavía está a la venta.",
                "/my-listings");
        return true;
    }

    // ---------- internals ----------

    private void confirm(Listing listing, Instant now) {
        try {
            listing.confirmAvailability(now);
        } catch (IllegalStateException exception) {
            throw new ListingInvalidStateException(exception.getMessage());
        }
        listingEventProducer.listingUpdated(listing);
    }

    private void sold(Listing listing, SoldVia via, Instant now) {
        try {
            listing.markSold(via, now);
        } catch (IllegalStateException exception) {
            throw new ListingInvalidStateException(exception.getMessage());
        }
        listingEventProducer.listingSold(listing);
    }

    private Listing findForToken(AvailabilityTokens.Claims claims) {
        return listingRepository.findByIdOptional(claims.listingId())
                .orElseThrow(() -> new BusinessRuleException(ListingErrorCodes.AVAILABILITY_TOKEN_INVALID,
                        "The link is not valid"));
    }

    private void notifyPriceDrop(Listing listing, BigDecimal oldPrice) {
        if (listing.publicPrice() == null) {
            // «Precio a consultar»: the price is not public, not even to who saved the listing.
            return;
        }
        String body = "Pasó de " + money(oldPrice, listing.getCurrency()) + " a "
                + money(listing.getPrice(), listing.getCurrency()) + ". Escríbale al vendedor antes de que se venda.";
        for (UUID userId : favoriteRepository.usersOf(listing.getId())) {
            if (userId.equals(listing.getSellerId())) {
                continue;
            }
            notificationPort.notify(userId, NotificationType.PRICE_DROP,
                    "Bajó de precio: " + shortTitle(listing), body, "/listings/" + listing.getId());
        }
    }

    static String money(BigDecimal amount, String currency) {
        NumberFormat format = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-CR"));
        format.setGroupingUsed(true);
        String symbol = "USD".equals(currency) ? "$" : "₡";
        return symbol + format.format(amount);
    }

    private static String shortTitle(Listing listing) {
        String text = listing.getBrand() != null
                ? (listing.getBrand() + " " + (listing.getModel() == null ? "" : listing.getModel()) + " "
                + (listing.getModelYear() == null ? "" : listing.getModelYear())).trim()
                : listing.getTitle();
        if (text == null || text.isBlank()) {
            text = "vehículo";
        }
        return text.length() > 80 ? text.substring(0, 80) : text;
    }

    private ListingResponse view(Listing listing) {
        return listingMapper.toResponse(listing, listingVehicleViews.forOwnerView(listing).orElse(null), true);
    }
}
