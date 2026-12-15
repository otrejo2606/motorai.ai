package ai.motoria.promotion.service;

import ai.motoria.common.port.ReferralPort;
import ai.motoria.common.signal.ListingCertifiedSignal;
import ai.motoria.common.signal.ListingPublishedSignal;
import ai.motoria.promotion.domain.PromotionSource;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.Optional;

/**
 * Free placements triggered by the listing module (add-captacion-mercado D7/D8), in the same transaction as the
 * publication or the certificate: the welcome gift for a seller's first listing (while the campaign lasts), the
 * placement included with a partner certificate and the referral reward.
 */
@ApplicationScoped
public class PromotionGiftObserver {

    @Inject
    PromotionGrants grants;

    @Inject
    ReferralPort referralPort;

    @ConfigProperty(name = "motoria.promotion.welcome.enabled", defaultValue = "true")
    boolean welcomeEnabled;

    @ConfigProperty(name = "motoria.promotion.welcome.days", defaultValue = "7")
    int welcomeDays;

    /** Last moment of the welcome campaign (ISO-8601); empty means no end date. */
    @ConfigProperty(name = "motoria.promotion.welcome.until")
    Optional<String> welcomeUntil;

    @ConfigProperty(name = "motoria.promotion.certification.days", defaultValue = "7")
    int certificationDays;

    void onPublished(@Observes ListingPublishedSignal signal) {
        if (!signal.firstPublication()) {
            return;
        }
        if (welcomeActive(Instant.now())) {
            grants.grant(signal.listingId(), welcomeDays, PromotionSource.WELCOME);
        }
        referralPort.referrerOf(signal.sellerId())
                .ifPresent(referrer -> grants.rewardReferral(referrer, signal.sellerId()));
    }

    void onCertified(@Observes ListingCertifiedSignal signal) {
        grants.grant(signal.listingId(), certificationDays, PromotionSource.CERTIFICATION);
    }

    boolean welcomeActive(Instant now) {
        if (!welcomeEnabled) {
            return false;
        }
        String until = welcomeUntil.map(String::trim).orElse("");
        if (until.isEmpty()) {
            return true;
        }
        try {
            return now.isBefore(Instant.parse(until));
        } catch (RuntimeException exception) {
            Log.warnv("motoria.promotion.welcome.until is not an ISO-8601 instant: {0}", until);
            return false;
        }
    }
}
