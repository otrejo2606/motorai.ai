package ai.motoria.user.service;

import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.user.domain.Consent;
import ai.motoria.user.domain.ConsentTextVersions;
import ai.motoria.user.domain.ConsentType;
import ai.motoria.user.repository.ConsentRepository;
import io.quarkus.logging.Log;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Brings to the consent ledger the acceptance the user gave in the identity provider when the account was created:
 * the mandatory checkbox «acepto los Términos y la Política de privacidad», whose label states the authorization to
 * process personal data (Ley 8968). Keycloak keeps the date (user attribute {@code terms_and_conditions}) and puts it
 * in the access token ({@code terms_accepted_at}); here it becomes the {@link ConsentType#DATA_PROCESSING} decision,
 * dated at the acceptance and with the text version in force that day.
 *
 * <p>It is imported once and only while the user has no decision of that type: a user who later revokes it keeps the
 * revocation. Accounts created before the checkbox existed have no claim and nothing is imported for them.
 */
@ApplicationScoped
public class RegistrationConsentService {

    static final ConsentType TYPE = ConsentType.DATA_PROCESSING;

    @Inject
    ConsentRepository consentRepository;

    @Inject
    RegistrationConsentRecorder recorder;

    @Inject
    UserProfileService userProfileService;

    @Inject
    ConsentService consentService;

    @Inject
    CurrentUser currentUser;

    /** {@code version@since} entries, see {@link ConsentTextVersions}; empty while the text never changed. */
    @ConfigProperty(name = "motoria.consent.text-version-history")
    Optional<String> versionHistory = Optional.empty();

    ConsentTextVersions versions = ConsentTextVersions.parse(null);

    @PostConstruct
    void init() {
        versions = ConsentTextVersions.parse(versionHistory.orElse(null));
    }

    /**
     * Imports the caller's registration consent when the token carries the acceptance date and the ledger has no
     * decision of that type yet. Never fails the request: the page that called it must still load.
     *
     * @return true when a decision was stored now
     */
    public boolean importForCaller() {
        Optional<Instant> acceptedAt = currentUser.termsAcceptedAt();
        if (acceptedAt.isEmpty()) {
            return false;
        }
        UUID userId = currentUser.id();
        try {
            List<Consent> decisions = consentRepository.listByUser(userId);
            if (decisions.stream().anyMatch(decision -> decision.getConsentType() == TYPE)) {
                return false;
            }
            // The decision references the profile (consent_user_fk).
            userProfileService.findOrCreate(userId);
            String version = versions.at(acceptedAt.get(), consentService.currentTextVersion(TYPE));
            recorder.record(Consent.atRegistration(userId, TYPE, version, acceptedAt.get()));
            Log.infov("user.consent.registration-imported user={0} version={1}", userId, version);
            return true;
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                // A concurrent request of the same user imported it first.
                return false;
            }
            Log.warnv(exception, "user.consent.registration-import-failed user={0}", userId);
            return false;
        }
    }
}
