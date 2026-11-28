package ai.motoria.notary.domain;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.notary.NotaryFixtures;
import ai.motoria.notary.exception.NotaryErrorCodes;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Life cycle, manual verification and assignability of an allied notary (add-inscripcion-notarios, design D2, D3, D6).
 */
class NotaryApplicationTest {

    private final LocalDate today = LocalDate.of(2026, 11, 28);
    private final Instant now = Instant.parse("2026-11-28T15:00:00Z");

    @Test
    void newApplicationStartsAsDraftAndIsNotAssignable() {
        NotaryApplication application = NotaryApplication.start(java.util.UUID.randomUUID(), "CR");

        assertEquals(NotaryStatus.DRAFT, application.getStatus());
        assertFalse(application.isAssignable(today));
        assertEquals(ExpiryAlert.NONE, application.expiryAlert(today, 30));
    }

    @Test
    void approvedNotaryWithEveryCredentialVerifiedIsAssignable() {
        NotaryApplication application = approved();

        assertEquals(NotaryStatus.ACTIVE, application.getStatus());
        assertNotNull(application.getActivatedAt());
        assertTrue(application.isAssignable(today));
    }

    @Test
    void approvalNeedsEveryCredentialVerifiedAndEveryDocumentAccepted() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        application.submit(now);
        Map<NotaryDocumentType, NotaryDocument> pending = NotaryFixtures.documents(application, DocumentReviewStatus.PENDING);

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> application.approve("admin-1", now, today, pending));

        assertEquals(NotaryErrorCodes.NOTARY_APPROVAL_INCOMPLETE, error.getCode());
        assertTrue(error.getDetails().contains(NotaryErrorCodes.NOTARY_CREDENTIAL_UNVERIFIED));
        assertTrue(error.getDetails().contains(NotaryCredential.LIABILITY_POLICY.name()));
        assertTrue(error.getDetails().contains(NotaryErrorCodes.NOTARY_DOCUMENT_NOT_ACCEPTED));
        assertEquals(NotaryStatus.PENDING, application.getStatus());
    }

    @Test
    void verificationKeepsWhoAndWhen() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        application.submit(now);

        application.verifyCredential(NotaryCredential.DNN_HABILITATION, true, "admin-1", now);

        assertTrue(application.isVerified(NotaryCredential.DNN_HABILITATION));
        assertEquals("admin-1", application.verifiedBy(NotaryCredential.DNN_HABILITATION));
        assertEquals(now, application.verifiedAt(NotaryCredential.DNN_HABILITATION));

        application.verifyCredential(NotaryCredential.DNN_HABILITATION, false, "admin-1", now);
        assertFalse(application.isVerified(NotaryCredential.DNN_HABILITATION));
    }

    @Test
    void digitalSignatureCannotBeVerifiedWhenTheNotaryDeclaresNone() {
        NotaryApplication application = NotaryApplication.start(java.util.UUID.randomUUID(), "CR");
        NotaryDetails details = withoutSignature(NotaryFixtures.completeDetails(today));
        application.applyDetails(details, NotaryFixtures.protectedId());
        application.submit(now);

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> application.verifyCredential(NotaryCredential.DIGITAL_SIGNATURE, true, "admin-1", now));

        assertEquals(NotaryErrorCodes.NOTARY_CREDENTIAL_NOT_APPLICABLE, error.getCode());
        assertFalse(application.requiredCredentials().contains(NotaryCredential.DIGITAL_SIGNATURE));
    }

    @Test
    void pendingApplicationCannotBeEditedByTheApplicant() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        application.submit(now);

        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> application.applyDetails(NotaryFixtures.completeDetails(today), null));

        assertEquals(NotaryErrorCodes.NOTARY_NOT_EDITABLE, error.getCode());
    }

    @Test
    void rejectionNeedsAReasonAndAllowsCorrectingAndSubmittingAgain() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        application.submit(now);

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> application.reject("admin-1", "  ", now));
        assertEquals(NotaryErrorCodes.NOTARY_REASON_REQUIRED, error.getCode());

        NotaryStatusChange change = application.reject("admin-1", "El carne no aparece en la consulta del Colegio", now);
        assertEquals(NotaryStatus.REJECTED, application.getStatus());
        assertEquals(NotaryStatus.PENDING, change.getFromStatus());
        assertEquals("El carne no aparece en la consulta del Colegio", application.getDecisionReason());

        application.applyDetails(NotaryFixtures.completeDetails(today), null);
        application.submit(now);
        assertEquals(NotaryStatus.PENDING, application.getStatus());
        assertNull(application.getDecisionReason());
    }

    @Test
    void requestChangesThenResubmit() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        application.submit(now);

        application.requestChanges("admin-1", "Suba la constancia de la DNN vigente", now);

        assertEquals(NotaryStatus.CHANGES_REQUESTED, application.getStatus());
        assertTrue(application.getStatus().canBeSubmitted());
    }

    @Test
    void changingASectionClearsOnlyItsVerification() {
        NotaryApplication application = approved();
        NotaryDetails details = NotaryFixtures.completeDetails(today);
        NotaryDetails renewedPolicy = new NotaryDetails(details.person(), details.bar(), details.dnn(),
                details.signature(), details.office(),
                new NotaryDetails.Policy("Aseguradora de Prueba", "RC-2027-001", details.policy().amount(),
                        details.policy().currency(), today, today.plusYears(2)));

        application.applyDetails(renewedPolicy, null);

        assertFalse(application.isVerified(NotaryCredential.LIABILITY_POLICY));
        assertTrue(application.isVerified(NotaryCredential.DNN_HABILITATION));
        assertTrue(application.isVerified(NotaryCredential.BAR_STANDING));
        assertFalse(application.isAssignable(today), "an unverified renewal is not assignable until checked again");
    }

    @Test
    void replacingADocumentClearsTheCredentialItSupports() {
        NotaryApplication application = approved();

        application.documentReplaced(NotaryDocumentType.DNN_CERTIFICATE);

        assertFalse(application.isVerified(NotaryCredential.DNN_HABILITATION));
        assertTrue(application.isVerified(NotaryCredential.LIABILITY_POLICY));
    }

    @Test
    void identityAndRegistrationNumbersAreLockedAfterTheApproval() {
        NotaryApplication application = approved();
        NotaryDetails details = NotaryFixtures.completeDetails(today);
        NotaryDetails otherCard = new NotaryDetails(details.person(),
                new NotaryDetails.Bar("99999", details.bar().admissionDate(), true,
                        details.bar().standingCertificateDate(), details.bar().standingValidUntil()),
                details.dnn(), details.signature(), details.office(), details.policy());

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> application.applyDetails(otherCard, null));

        assertEquals(NotaryErrorCodes.NOTARY_IDENTITY_LOCKED, error.getCode());
    }

    @Test
    void expiredHabilitationMakesTheNotaryNotAssignableAndRaisesTheAlert() {
        NotaryApplication application = approved();
        LocalDate afterExpiry = today.plusYears(1).plusDays(1);

        assertFalse(application.isAssignable(afterExpiry));
        assertEquals(ExpiryAlert.EXPIRED, application.expiryAlert(afterExpiry, 30));
        assertTrue(application.lapsedCredentials(afterExpiry).contains(NotaryCredential.DNN_HABILITATION));
    }

    @Test
    void expiredPolicyAloneMakesTheNotaryNotAssignable() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        NotaryDetails details = NotaryFixtures.completeDetails(today);
        application.applyDetails(new NotaryDetails(details.person(), details.bar(), details.dnn(), details.signature(),
                details.office(), new NotaryDetails.Policy("Aseguradora de Prueba", "RC-1", details.policy().amount(),
                PolicyCurrency.USD, today.minusYears(1), today.plusDays(10))), null);
        approve(application);

        assertTrue(application.isAssignable(today));
        assertEquals(ExpiryAlert.EXPIRING_SOON, application.expiryAlert(today, 30));
        assertEquals(today.plusDays(10), application.getEarliestExpiryOn());
        assertFalse(application.isAssignable(today.plusDays(11)));
        assertEquals(List.of(NotaryCredential.LIABILITY_POLICY), application.lapsedCredentials(today.plusDays(11)));
    }

    @Test
    void thirtyDaysWarningIncludesTheLastDay() {
        NotaryApplication application = approved();
        LocalDate thirtyDaysBefore = today.plusYears(1).minusDays(30);

        assertEquals(ExpiryAlert.EXPIRING_SOON, application.expiryAlert(thirtyDaysBefore, 30));
        assertEquals(ExpiryAlert.NONE, application.expiryAlert(thirtyDaysBefore.minusDays(1), 30));
    }

    @Test
    void lapseIsMarkedOnceAndClearedWhenRenewed() {
        NotaryApplication application = approved();
        LocalDate afterExpiry = today.plusYears(1).plusDays(1);

        assertTrue(application.refreshLapse(afterExpiry, now));
        assertNotNull(application.getLapsedAt());
        assertFalse(application.refreshLapse(afterExpiry, now), "the lapse is published only once");

        assertFalse(application.refreshLapse(today, now));
        assertNull(application.getLapsedAt());
    }

    @Test
    void suspendedNotaryIsNotAssignableAndCanBeReinstated() {
        NotaryApplication application = approved();
        Map<NotaryDocumentType, NotaryDocument> accepted = NotaryFixtures.documents(application, DocumentReviewStatus.ACCEPTED);

        application.suspend("admin-1", "Queja en revision ante la DNN", now);
        assertEquals(NotaryStatus.SUSPENDED, application.getStatus());
        assertFalse(application.isAssignable(today));

        application.reinstate("admin-1", null, now, today, accepted);
        assertEquals(NotaryStatus.ACTIVE, application.getStatus());
        assertTrue(application.isAssignable(today));
    }

    @Test
    void reinstatingALapsedNotaryIsRefused() {
        NotaryApplication application = approved();
        Map<NotaryDocumentType, NotaryDocument> accepted = NotaryFixtures.documents(application, DocumentReviewStatus.ACCEPTED);
        application.suspend("admin-1", "Constancia vencida", now);

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> application.reinstate("admin-1", null, now, today.plusYears(2), accepted));

        assertTrue(error.getDetails().contains(NotaryErrorCodes.NOTARY_CREDENTIAL_LAPSED));
    }

    @Test
    void onlyAnActiveNotaryCanBeSuspended() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);

        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> application.suspend("admin-1", "Motivo valido", now));

        assertEquals(NotaryErrorCodes.NOTARY_INVALID_STATE, error.getCode());
    }

    @Test
    void consentIsRecordedWithTheVersionAndAskedAgainForANewOne() {
        NotaryApplication application = NotaryApplication.start(java.util.UUID.randomUUID(), "CR");

        application.recordConsents(true, "2026-11", true, "2026-11", "applicant-1", now);
        assertTrue(application.hasCurrentConsents("2026-11", "2026-11"));
        assertEquals(now, application.getDataConsentAt());
        assertFalse(application.hasCurrentConsents("2027-01", "2026-11"));

        application.recordConsents(false, "2026-11", true, "2026-11", "applicant-1", now);
        assertNull(application.getDataConsentVersion());
        assertEquals(now, application.getDataConsentRevokedAt(), "unchecking the box records the withdrawal");
        assertEquals("2026-11", application.getDataConsentRevokedVersion());
        assertEquals("applicant-1", application.getDataConsentRevokedBy());
    }

    @Test
    void withdrawingAConsentIsRecordedInAnyStatusAndMakesTheNotaryNotAssignable() {
        NotaryApplication application = approved();
        assertTrue(application.isAssignable(today));

        assertTrue(application.withdrawConsent(NotaryConsent.DATA_PROCESSING, "applicant-1", now));

        assertFalse(application.hasConsents());
        assertFalse(application.isAssignable(today));
        assertEquals(NotaryStatus.ACTIVE, application.getStatus());
        assertEquals(NotaryFixtures.VERSION, application.getDataConsentRevokedVersion());
        assertEquals("applicant-1", application.getDataConsentRevokedBy());
        assertFalse(application.withdrawConsent(NotaryConsent.DATA_PROCESSING, "applicant-1", now),
                "nothing to withdraw the second time");
    }

    @Test
    void consentCanBeWithdrawnWhilePending() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        application.submit(now);

        assertTrue(application.withdrawConsent(NotaryConsent.TERMS, "applicant-1", now));

        assertNull(application.getTermsVersion());
        assertEquals(now, application.getTermsRevokedAt());
        assertTrue(application.approvalProblems(today, NotaryFixtures.documents(application, DocumentReviewStatus.ACCEPTED))
                .contains(NotaryErrorCodes.NOTARY_CONSENT_WITHDRAWN));
    }

    @Test
    void creationChangeStartsTheHistoryAtDraft() {
        NotaryApplication application = NotaryApplication.start(java.util.UUID.randomUUID(), "CR");

        NotaryStatusChange change = application.creationChange(now);

        assertNull(change.getFromStatus());
        assertEquals(NotaryStatus.DRAFT, change.getToStatus());
        assertEquals(application.getId(), change.getApplicationId());
    }

    @Test
    void officeHoursRoundTripThroughTheStoredText() {
        OfficeHours slot = new OfficeHours(java.time.DayOfWeek.FRIDAY, java.time.LocalTime.of(8, 30),
                java.time.LocalTime.of(12, 0));

        assertEquals("FRIDAY 08:30 12:00", slot.toStored());
        assertEquals(slot, OfficeHours.fromStored(slot.toStored()).orElseThrow());
        assertTrue(OfficeHours.fromStored("FRIDAY 8h 12h").isEmpty());
    }

    private NotaryApplication approved() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        approve(application);
        return application;
    }

    private void approve(NotaryApplication application) {
        application.submit(now);
        for (NotaryCredential credential : application.requiredCredentials()) {
            application.verifyCredential(credential, true, "admin-1", now);
        }
        application.approve("admin-1", now, today, NotaryFixtures.documents(application, DocumentReviewStatus.ACCEPTED));
    }

    private static NotaryDetails withoutSignature(NotaryDetails details) {
        NotaryDetails.Office office = details.office();
        return new NotaryDetails(details.person(), details.bar(), details.dnn(), new NotaryDetails.Signature(false, null),
                new NotaryDetails.Office(office.name(), office.province(), office.canton(), office.district(),
                        office.address(), office.phone(), office.hours(), office.modalities(), false, office.coverage()),
                details.policy());
    }
}
