package ai.motoria.listing.service;

import ai.motoria.listing.repository.ListingViewRepository;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.redis.datasource.RedisDataSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Counts a view of a public listing page (add-captacion-mercado D3): one per visitor and day, keyed by a hash of the
 * address and the browser so no personal data is kept. Never breaks the page: any failure only skips the count.
 */
@ApplicationScoped
public class ListingViewCounter {

    static final ZoneId COSTA_RICA = ZoneId.of("America/Costa_Rica");

    @Inject
    RedisDataSource redisDataSource;

    @Inject
    ListingViewRepository listingViewRepository;

    public void record(UUID listingId, String clientAddress, String userAgent) {
        try {
            LocalDate day = LocalDate.now(COSTA_RICA);
            String visitor = hash(listingId + "|" + clientAddress + "|" + (userAgent == null ? "" : userAgent));
            String key = "listing:view:" + listingId + ":" + day + ":" + visitor;
            boolean first = redisDataSource.value(String.class).setnx(key, "1");
            if (first) {
                redisDataSource.key().expire(key, Duration.ofHours(26));
                QuarkusTransaction.requiringNew().run(() -> listingViewRepository.increment(listingId, day));
            }
        } catch (RuntimeException exception) {
            Log.debugf("View of listing %s not counted: %s", listingId, exception.getMessage());
        }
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
