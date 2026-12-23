package ai.motoria.user.service;

import ai.motoria.user.domain.Consent;
import ai.motoria.user.repository.ConsentRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Stores the registration consent in its own transaction: when two first requests of the same user import it at the
 * same time, the loser fails on the primary key here and the caller's transaction is not affected.
 */
@ApplicationScoped
public class RegistrationConsentRecorder {

    @Inject
    ConsentRepository consentRepository;

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void record(Consent consent) {
        consentRepository.persistAndFlush(consent);
    }
}
