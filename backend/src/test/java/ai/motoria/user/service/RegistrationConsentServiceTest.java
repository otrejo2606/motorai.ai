package ai.motoria.user.service;

import ai.motoria.common.security.CurrentUser;
import ai.motoria.user.domain.Consent;
import ai.motoria.user.domain.ConsentLedger;
import ai.motoria.user.domain.ConsentTextVersions;
import ai.motoria.user.domain.ConsentType;
import ai.motoria.user.domain.UserProfile;
import ai.motoria.user.repository.ConsentRepository;
import jakarta.persistence.PersistenceException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The acceptance of the registration checkbox (Keycloak) becomes the data processing consent of the ledger.
 */
class RegistrationConsentServiceTest {

    private static final Instant ACCEPTED_AT = Instant.parse("2026-12-23T02:30:00Z");

    private final UUID userId = UUID.randomUUID();
    private ConsentRepository repository;
    private RegistrationConsentRecorder recorder;
    private UserProfileService profiles;
    private CurrentUser currentUser;
    private RegistrationConsentService service;

    @BeforeEach
    void setUp() {
        repository = mock(ConsentRepository.class);
        recorder = mock(RegistrationConsentRecorder.class);
        profiles = mock(UserProfileService.class);
        currentUser = mock(CurrentUser.class);
        ConsentService consents = mock(ConsentService.class);
        when(consents.currentTextVersion(ConsentType.DATA_PROCESSING)).thenReturn("2027-03");
        when(currentUser.id()).thenReturn(userId);
        when(currentUser.termsAcceptedAt()).thenReturn(Optional.of(ACCEPTED_AT));
        when(repository.listByUser(userId)).thenReturn(List.of());
        when(profiles.findOrCreate(userId)).thenReturn(UserProfile.create(userId, null, "CR"));

        service = new RegistrationConsentService();
        service.consentRepository = repository;
        service.recorder = recorder;
        service.userProfileService = profiles;
        service.consentService = consents;
        service.currentUser = currentUser;
    }

    @Test
    void theAcceptanceIsStoredOnceWithItsDateAndNoAddress() {
        assertTrue(service.importForCaller());

        ArgumentCaptor<Consent> stored = ArgumentCaptor.forClass(Consent.class);
        verify(recorder).record(stored.capture());
        Consent consent = stored.getValue();
        assertEquals(userId, consent.getUserId());
        assertEquals(ConsentType.DATA_PROCESSING, consent.getConsentType());
        assertTrue(consent.isGranted());
        assertEquals(ACCEPTED_AT, consent.getDecidedAt());
        assertEquals("2027-03", consent.getTextVersion());
        // The address of this request is not the one of the registration: none is stored.
        assertNull(consent.getIpAddress());
        // The same user always gets the same id: a second import is a primary key conflict, not a second decision.
        assertEquals(Consent.registrationId(userId, ConsentType.DATA_PROCESSING), consent.getId());
        verify(profiles).findOrCreate(userId);
    }

    @Test
    void theVersionIsTheOneInForceWhenTheUserAccepted() {
        service.versions = ConsentTextVersions.parse("2026-11@2026-11-01,2027-03@2027-03-15");

        assertTrue(service.importForCaller());

        ArgumentCaptor<Consent> stored = ArgumentCaptor.forClass(Consent.class);
        verify(recorder).record(stored.capture());
        assertEquals("2026-11", stored.getValue().getTextVersion());
    }

    @Test
    void anAccountWithoutTheClaimImportsNothing() {
        when(currentUser.termsAcceptedAt()).thenReturn(Optional.empty());

        assertFalse(service.importForCaller());

        verify(repository, never()).listByUser(any());
        verify(recorder, never()).record(any());
    }

    @Test
    void aRevocationIsNeverOverridden() {
        Consent revoked = Consent.decide(userId, ConsentType.DATA_PROCESSING, "2027-03", false, ACCEPTED_AT.plusSeconds(3600), null);
        when(repository.listByUser(userId)).thenReturn(List.of(revoked));

        assertFalse(service.importForCaller());

        verify(recorder, never()).record(any());
        assertFalse(ConsentLedger.isGranted(List.of(revoked), ConsentType.DATA_PROCESSING));
    }

    @Test
    void aDecisionOfAnotherTypeDoesNotBlockTheImport() {
        Consent other = Consent.decide(userId, ConsentType.MODEL_TRAINING, "2027-03", true, ACCEPTED_AT, null);
        when(repository.listByUser(userId)).thenReturn(List.of(other));

        assertTrue(service.importForCaller());
    }

    @Test
    void aConcurrentImportOfTheSameUserIsNotAnError() {
        doThrow(new PersistenceException("flush failed", new ConstraintViolationException(
                "duplicate", new SQLException("duplicate key", "23505"), "consent_pkey")))
                .when(recorder).record(any());

        assertFalse(service.importForCaller());
    }

    @Test
    void aStorageFailureDoesNotBreakTheRequest() {
        doThrow(new PersistenceException("connection lost")).when(recorder).record(any());

        assertFalse(service.importForCaller());
    }
}
