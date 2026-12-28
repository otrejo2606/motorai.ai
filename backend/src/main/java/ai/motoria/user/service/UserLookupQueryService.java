package ai.motoria.user.service;

import ai.motoria.common.port.UserLookupPort;
import ai.motoria.user.domain.ConsentLedger;
import ai.motoria.user.domain.ConsentType;
import ai.motoria.user.domain.UserProfile;
import ai.motoria.user.repository.ConsentRepository;
import ai.motoria.user.repository.UserProfileRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Implementation of the shared {@link UserLookupPort} owned by the user module. */
@ApplicationScoped
public class UserLookupQueryService implements UserLookupPort {

    @Inject
    UserProfileRepository userProfileRepository;

    @Inject
    ConsentRepository consentRepository;

    @Override
    public Optional<UUID> findUserIdByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        // user_profile.email has no unique index: two profiles with the same address (an account recreated in the
        // identity provider, data older than the verified-e-mail rule) are ambiguous and identify nobody.
        List<UserProfile> matches = userProfileRepository
                .find("lower(email) = ?1", email.trim().toLowerCase(Locale.ROOT))
                .page(0, 2)
                .list();
        return matches.size() == 1 ? Optional.of(matches.get(0).getId()) : Optional.empty();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Optional<UUID> findUserIdByPhone(String phone) {
        String digits = phone == null ? "" : phone.replaceAll("\\D", "");
        if (digits.length() < 8) {
            return Optional.empty();
        }
        List<Object> ids = userProfileRepository.getEntityManager()
                .createNativeQuery("SELECT id FROM usr.user_profile"
                        + " WHERE right(regexp_replace(phone, '[^0-9]', '', 'g'), 8) = :last8 LIMIT 2")
                .setParameter("last8", digits.substring(digits.length() - 8))
                .getResultList();
        return ids.size() == 1 ? Optional.of(UUID.fromString(ids.get(0).toString())) : Optional.empty();
    }

    @Override
    public boolean hasGranted(UUID userId, SharedConsent consent) {
        return ConsentLedger.isGranted(consentRepository.listByUser(userId), ConsentType.valueOf(consent.name()));
    }
}
