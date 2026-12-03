package ai.motoria.user.service;

import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.user.repository.UserProfileRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of the shared {@link UserContactPort} owned by the user module (add-citas-y-compraventa, design D8).
 * Only name, phone and e-mail; never the identity number.
 */
@ApplicationScoped
public class UserContactQueryService implements UserContactPort {

    @Inject
    UserProfileRepository userProfileRepository;

    @Override
    @Transactional
    public Optional<UserContactSnapshot> findContact(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return userProfileRepository.findByIdOptional(userId)
                .map(profile -> new UserContactSnapshot(
                        profile.getId(),
                        profile.getFullName(),
                        profile.getPhone(),
                        profile.getEmail()));
    }
}
