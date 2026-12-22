package ai.motoria.user.service;

import ai.motoria.common.port.NotarialIdentityPort;
import ai.motoria.common.security.PersonalDataCipher;
import ai.motoria.user.repository.UserProfileRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Optional;
import java.util.UUID;

/**
 * Identity of a party for the notarial deed (add-modulo-notarios). Decrypts the identity document only on demand; a
 * value that cannot be decrypted is returned as null rather than failing the file.
 */
@ApplicationScoped
public class NotarialIdentityAdapter implements NotarialIdentityPort {

    @Inject
    UserProfileRepository userProfileRepository;

    @Inject
    PersonalDataCipher cipher;

    @Override
    public Optional<NotarialIdentity> findForDeed(UUID userId) {
        return userProfileRepository.findByIdOptional(userId).map(profile -> new NotarialIdentity(
                profile.getId(),
                profile.getFullName(),
                decrypt(profile.getIdTypeEnc()),
                decrypt(profile.getIdNumberEnc()),
                profile.getIdNumberLast4(),
                profile.getIdentityLevel().rank()));
    }

    private String decrypt(String stored) {
        if (stored == null || stored.isBlank()) {
            return null;
        }
        try {
            return cipher.decrypt(stored);
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
