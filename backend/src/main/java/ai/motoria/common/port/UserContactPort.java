package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code user} (add-citas-y-compraventa, design D8). Contact data of a party (name, phone and e-mail of
 * the profile) that the appointment module shows to the other party only once the appointment is confirmed, and the
 * notary module shows to the assigned notary only with the consent of that party. Callers must apply those rules: the
 * port itself does not know who asks.
 */
public interface UserContactPort {

    Optional<UserContactSnapshot> findContact(UUID userId);
}
