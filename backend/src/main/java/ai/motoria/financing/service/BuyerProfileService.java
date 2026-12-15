package ai.motoria.financing.service;

import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.common.port.UserLookupPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.domain.BuyerProfile;
import ai.motoria.financing.dto.FinancingViews.MyFinancialProfile;
import ai.motoria.financing.dto.FinancingViews.ProfileRequest;
import ai.motoria.financing.repository.BuyerProfileRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * The buyer's own financial profile (add-estudio-crediticio D3): only its owner reads, changes or deletes it. Sent
 * requests keep their own copy, so deleting the profile does not change what a bank already received.
 */
@ApplicationScoped
public class BuyerProfileService {

    @Inject
    BuyerProfileRepository profileRepository;

    @Inject
    UserIdentityPort userIdentityPort;

    @Inject
    UserLookupPort userLookupPort;

    @Inject
    CurrentUser currentUser;

    @Transactional
    public MyFinancialProfile mine() {
        UUID userId = currentUser.id();
        return view(userId, profileRepository.findByIdOptional(userId).orElse(null));
    }

    @Transactional
    public MyFinancialProfile save(ProfileRequest request) {
        UUID userId = currentUser.id();
        BuyerProfile profile = profileRepository.findByIdOptional(userId).orElseGet(() -> {
            BuyerProfile created = BuyerProfile.create(userId);
            return created;
        });
        profile.update(request.currency(), request.netMonthlyIncome(),
                request.otherMonthlyIncome() == null ? BigDecimal.ZERO : request.otherMonthlyIncome(),
                request.monthlyExpenses(),
                request.monthlyDebtPayments() == null ? BigDecimal.ZERO : request.monthlyDebtPayments(),
                request.employmentType(), request.employmentMonths());
        if (!profileRepository.isPersistent(profile)) {
            profileRepository.persist(profile);
        }
        profileRepository.flush();
        return view(userId, profile);
    }

    @Transactional
    public void delete() {
        profileRepository.deleteById(currentUser.id());
    }

    Optional<BuyerProfile> profileOf(UUID userId) {
        return profileRepository.findByIdOptional(userId);
    }

    int identityRank(UUID userId) {
        return userIdentityPort.findIdentity(userId).map(UserIdentitySnapshot::identityRank).orElse(1);
    }

    boolean bankConsent(UUID userId) {
        return userLookupPort.hasGranted(userId, UserLookupPort.SharedConsent.SHARE_BANK);
    }

    private MyFinancialProfile view(UUID userId, BuyerProfile profile) {
        return new MyFinancialProfile(profile == null ? null : FinancingViewMapper.profile(profile),
                identityRank(userId), bankConsent(userId));
    }
}
