package ai.motoria.user.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.PromotionCreditPort;
import ai.motoria.common.port.ReferralPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.user.domain.UserProfile;
import ai.motoria.user.dto.ReferralViews.Referral;
import ai.motoria.user.exception.UserErrorCodes;
import ai.motoria.user.repository.UserProfileRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * "Invitá a un amigo" (add-captacion-mercado D7): each person has a code; a new person can enter one during their first
 * 30 days. When the invited person publishes their first listing the referrer earns a featured credit (promotion
 * module), at most {@code motoria.referral.max-rewards-per-month} a month.
 */
@ApplicationScoped
public class ReferralService implements ReferralPort {

    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    static final int CODE_LENGTH = 8;
    static final Duration ATTACH_WINDOW = Duration.ofDays(30);
    private static final SecureRandom RANDOM = new SecureRandom();

    @Inject
    UserProfileRepository userProfileRepository;

    @Inject
    UserProfileService userProfileService;

    @Inject
    CurrentUser currentUser;

    @Inject
    PromotionCreditPort promotionCreditPort;

    @ConfigProperty(name = "motoria.promotion.portal-base-url", defaultValue = "http://localhost:5173")
    String portalBaseUrl;

    @ConfigProperty(name = "motoria.referral.max-rewards-per-month", defaultValue = "5")
    int maxRewardsPerMonth;

    @Transactional
    public Referral mine() {
        UserProfile profile = userProfileService.findOrCreate(currentUser.id());
        if (profile.getReferralCode() == null) {
            profile.assignReferralCode(uniqueCode());
        }
        String base = portalBaseUrl.endsWith("/") ? portalBaseUrl.substring(0, portalBaseUrl.length() - 1) : portalBaseUrl;
        return new Referral(profile.getReferralCode(), base + "/?ref=" + profile.getReferralCode(),
                userProfileRepository.count("referredBy", profile.getId()),
                promotionCreditPort.referralRewards(profile.getId()), maxRewardsPerMonth);
    }

    @Transactional
    public void attach(String rawCode) {
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase(Locale.ROOT);
        if (!code.matches("[" + ALPHABET + "]{" + CODE_LENGTH + "}")) {
            throw new InvalidRequestException(UserErrorCodes.REFERRAL_CODE_INVALID, "The code is not valid");
        }
        UserProfile profile = userProfileService.findOrCreate(currentUser.id());
        if (profile.getReferredBy() != null) {
            throw new BusinessRuleException(UserErrorCodes.REFERRAL_ALREADY_SET, "You already entered a code");
        }
        if (profile.getCreatedAt() != null && profile.getCreatedAt().isBefore(Instant.now().minus(ATTACH_WINDOW))) {
            throw new BusinessRuleException(UserErrorCodes.REFERRAL_TOO_LATE,
                    "A code can only be entered during the first 30 days");
        }
        UserProfile referrer = userProfileRepository.find("referralCode", code).firstResultOptional()
                .orElseThrow(() -> new InvalidRequestException(UserErrorCodes.REFERRAL_CODE_INVALID,
                        "The code is not valid"));
        if (referrer.getId().equals(profile.getId())) {
            throw new BusinessRuleException(UserErrorCodes.REFERRAL_SELF, "You cannot use your own code");
        }
        profile.referredBy(referrer.getId(), Instant.now());
    }

    @Override
    @Transactional
    public Optional<UUID> referrerOf(UUID userId) {
        return userProfileRepository.findByIdOptional(userId).map(UserProfile::getReferredBy);
    }

    private String uniqueCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            String code = randomCode();
            if (userProfileRepository.count("referralCode", code) == 0) {
                return code;
            }
        }
        throw new IllegalStateException("Could not create a referral code");
    }

    static String randomCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
