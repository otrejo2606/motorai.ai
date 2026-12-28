package ai.motoria.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Referrals (add-captacion-mercado D7). */
public final class ReferralViews {

    private ReferralViews() {
    }

    public record Referral(String code, String link, long invited, long rewarded, int maxRewardsPerMonth) {
    }

    public record AttachReferral(@NotBlank @Size(max = 12) String code) {
    }
}
