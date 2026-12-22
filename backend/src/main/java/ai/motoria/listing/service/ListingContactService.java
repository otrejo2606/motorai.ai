package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.common.port.ListingContactGatePort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.ContactChannel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.repository.ListingViewRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.set.SetCommands;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;

/**
 * The two contact buttons of a listing page (add-plan-maestro-comercial D2 and D3): «Escribir al vendedor» opens the
 * WhatsApp the seller chose for this listing (the number never reaches the public page: the click goes through
 * {@link #sellerWhatsappUrl}) and «Pedir verificación» opens Motoria's WhatsApp. Both exit clicks are counted once per
 * visitor, day and button, keyed by a hash so no personal data is kept; counting never breaks the button.
 */
@ApplicationScoped
public class ListingContactService {

    static final String TEXT = "Hola, vi en Motoria el %s (%s). ¿Sigue disponible?";

    @Inject
    ListingAccess listingAccess;

    @Inject
    ListingViewRepository listingViewRepository;

    @Inject
    RedisDataSource redisDataSource;

    /** add-gama-alta-coleccion: «Solo compradores verificados» closes the public exit of a listing. */
    @Inject
    Instance<ListingContactGatePort> contactGates;

    @ConfigProperty(name = "motoria.whatsapp.default-country-code", defaultValue = "506")
    String defaultCountryCode;

    /** Sellers' WhatsApp a signed-in buyer may open per day (the number must not be harvested). */
    @ConfigProperty(name = "motoria.listing.whatsapp.daily-limit-per-user", defaultValue = "30")
    int dailyLimitPerUser = 30;

    @Inject
    CurrentUser currentUser;

    /** The seller chooses (or removes, with null or blank) the WhatsApp that buyers of this listing write to. */
    @Transactional
    public Listing updateContactWhatsapp(UUID listingId, String raw) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        listing.changeContactWhatsapp(normalize(raw, defaultCountryCode));
        return listing;
    }

    /** The owner explains a mileage difference (kilometraje por verificar); the analyst decides later. */
    @Transactional
    public Listing explainMileage(UUID listingId, String explanation) {
        Listing listing = listingAccess.find(listingId);
        listingAccess.assertOwner(listing);
        listing.explainMileage(explanation, java.time.Instant.now());
        return listing;
    }

    /**
     * wa.me link of the seller with an editable text that carries the name and the code of the listing; counts the
     * click. Only a published listing whose seller gave a WhatsApp has one.
     */
    @Transactional
    public String sellerWhatsappUrl(UUID listingId, String clientAddress, String userAgent) {
        for (ListingContactGatePort gate : contactGates == null ? java.util.List.<ListingContactGatePort>of() : contactGates) {
            if (gate.verifiedBuyersOnly(listingId)) {
                throw new ForbiddenOperationException(ListingContactGatePort.VERIFIED_BUYERS_ONLY,
                        "Only buyers with a verified identity can contact this seller");
            }
        }
        return verifiedBuyerWhatsappUrl(listingId, clientAddress, userAgent);
    }

    /**
     * The same link for a buyer the high-end module already allowed (add-gama-alta-coleccion): it does not ask the
     * contact gates again.
     */
    @Transactional
    public String verifiedBuyerWhatsappUrl(UUID listingId, String clientAddress, String userAgent) {
        Listing listing = listingAccess.find(listingId);
        if (listing.getStatus() != ListingStatus.PUBLISHED || listing.getContactWhatsapp() == null) {
            throw new NotFoundException(ListingErrorCodes.LISTING_NO_WHATSAPP, "The listing has no WhatsApp contact");
        }
        requireUnderDailyLimit(listing);
        record(listingId, ContactChannel.SELLER_WHATSAPP, clientAddress, userAgent);
        return waMe(listing.getContactWhatsapp(), String.format(TEXT, listing.displayName(),
                listing.getPublicCode() == null ? "Motoria" : listing.getPublicCode()));
    }

    /**
     * Each signed-in buyer opens at most {@code dailyLimitPerUser} different sellers' WhatsApp per day (repeating the
     * same listing does not count twice); the seller and the backoffice are not limited. The listings opened today are
     * a Redis set per buyer and day (SADD + SCARD): a listing over the limit is taken out of the set again, so asking
     * for it a second time is refused too. Without Redis the limit cannot be checked and the link is not given
     * (fail closed: the number must not be harvested).
     *
     * @throws QuotaExceededException          LISTING_WHATSAPP_LIMIT (429)
     * @throws DependencyUnavailableException LISTING_WHATSAPP_LIMIT_UNAVAILABLE (503) when Redis does not answer
     */
    void requireUnderDailyLimit(Listing listing) {
        UUID userId = currentUser.optionalId().orElseThrow(() -> new ForbiddenOperationException("AUTH_REQUIRED",
                "Sign in to contact the seller"));
        if (currentUser.isBackoffice() || userId.equals(listing.getSellerId())) {
            return;
        }
        LocalDate day = LocalDate.now(ListingViewCounter.COSTA_RICA);
        String opened = "listing:wa:opened:" + userId + ":" + day;
        String member = listing.getId().toString();
        boolean overLimit;
        try {
            SetCommands<String, String> sets = redisDataSource.set(String.class);
            if (sets.sadd(opened, member) == 0) {
                // Already opened today (and still in the set, so it was within the limit).
                return;
            }
            redisDataSource.key().expire(opened, Duration.ofHours(26));
            overLimit = sets.scard(opened) > dailyLimitPerUser;
            if (overLimit) {
                sets.srem(opened, member);
            }
        } catch (RuntimeException exception) {
            Log.warnf("WhatsApp daily limit not checked for listing %s: %s", listing.getId(), exception.getMessage());
            throw new DependencyUnavailableException(ListingErrorCodes.LISTING_WHATSAPP_LIMIT_UNAVAILABLE,
                    "The seller's WhatsApp is not available right now; try again in a few minutes");
        }
        if (overLimit) {
            throw new QuotaExceededException(ListingErrorCodes.LISTING_WHATSAPP_LIMIT,
                    "You opened too many sellers' WhatsApp today; try again tomorrow");
        }
    }

    /** Counts one exit click; any failure (unknown listing, Redis down) only skips the count. */
    public void record(UUID listingId, ContactChannel channel, String clientAddress, String userAgent) {
        try {
            LocalDate day = LocalDate.now(ListingViewCounter.COSTA_RICA);
            String visitor = hash(listingId + "|" + clientAddress + "|" + (userAgent == null ? "" : userAgent));
            String key = "listing:click:" + channel.name() + ":" + listingId + ":" + day + ":" + visitor;
            boolean first = redisDataSource.value(String.class).setnx(key, "1");
            if (first) {
                redisDataSource.key().expire(key, Duration.ofHours(26));
                QuarkusTransaction.requiringNew().run(() ->
                        listingViewRepository.incrementClick(listingId, day, channel.column()));
            }
        } catch (RuntimeException exception) {
            Log.debugf("Click %s of listing %s not counted: %s", channel, listingId, exception.getMessage());
        }
    }

    static String waMe(String digits, String text) {
        return "https://wa.me/" + digits + "?text=" + URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /**
     * Digits with country code: a local number of 8 digits gets the default country code. Null or blank removes it.
     *
     * @throws InvalidRequestException when it is not a phone number
     */
    static String normalize(String raw, String countryCode) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        if (!raw.strip().matches("^\\+?[0-9 ()\\-]{8,24}$")) {
            throw invalid();
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() == 8) {
            digits = countryCode + digits;
        }
        if (digits.length() < 10 || digits.length() > 15) {
            throw invalid();
        }
        return digits;
    }

    private static InvalidRequestException invalid() {
        return new InvalidRequestException(ListingErrorCodes.LISTING_INVALID_WHATSAPP,
                "Write the WhatsApp number with 8 digits or with its country code");
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
