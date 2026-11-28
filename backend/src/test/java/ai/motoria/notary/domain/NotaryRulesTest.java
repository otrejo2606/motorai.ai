package ai.motoria.notary.domain;

import ai.motoria.notary.NotaryFixtures;
import ai.motoria.notary.exception.NotaryErrorCodes;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Formats, coherence and completeness of the application (add-inscripcion-notarios, design D7).
 */
class NotaryRulesTest {

    private final LocalDate today = LocalDate.of(2026, 11, 28);

    @Test
    void completeDetailsHaveNoFormatProblems() {
        assertEquals(List.of(), NotaryRules.formatProblems(
                NotaryFixtures.completeDetails(today), NotaryIdType.NATIONAL_ID, "102340567", today));
    }

    @Test
    void cedulaNeedsNineDigitsAndDimexElevenOrTwelve() {
        NotaryDetails details = NotaryFixtures.completeDetails(today);

        assertTrue(NotaryRules.formatProblems(details, NotaryIdType.NATIONAL_ID, "12345678", today)
                .contains(NotaryErrorCodes.NOTARY_ID_NUMBER_INVALID));
        assertTrue(NotaryRules.formatProblems(details, NotaryIdType.NATIONAL_ID, "012345678", today)
                .contains(NotaryErrorCodes.NOTARY_ID_NUMBER_INVALID), "a cedula never starts with 0");
        assertFalse(NotaryRules.formatProblems(details, NotaryIdType.RESIDENT_ID, "15580123456", today)
                .contains(NotaryErrorCodes.NOTARY_ID_NUMBER_INVALID));
        assertFalse(NotaryRules.formatProblems(details, NotaryIdType.RESIDENT_ID, "155801234567", today)
                .contains(NotaryErrorCodes.NOTARY_ID_NUMBER_INVALID));
        assertTrue(NotaryRules.formatProblems(details, NotaryIdType.RESIDENT_ID, "1558012345", today)
                .contains(NotaryErrorCodes.NOTARY_ID_NUMBER_INVALID));
        assertTrue(NotaryRules.formatProblems(details, null, "102340567", today)
                .contains(NotaryErrorCodes.NOTARY_ID_TYPE_REQUIRED));
    }

    @Test
    void barCardMustBeNumeric() {
        NotaryDetails details = NotaryFixtures.completeDetails(today);
        NotaryDetails letters = new NotaryDetails(details.person(),
                new NotaryDetails.Bar("A123", details.bar().admissionDate(), true, details.bar().standingCertificateDate(),
                        details.bar().standingValidUntil()),
                details.dnn(), details.signature(), details.office(), details.policy());

        assertTrue(NotaryRules.formatProblems(letters, null, null, today).contains(NotaryErrorCodes.NOTARY_BAR_CARD_INVALID));
    }

    @Test
    void habilitationExpiryMustBeAfterTheHabilitation() {
        NotaryDetails details = NotaryFixtures.completeDetails(today);
        NotaryDetails incoherent = new NotaryDetails(details.person(), details.bar(),
                new NotaryDetails.Dnn("NOT-1234", today.minusYears(1), today.minusYears(1), true),
                details.signature(), details.office(), details.policy());

        assertTrue(NotaryRules.formatProblems(incoherent, null, null, today).contains(NotaryErrorCodes.NOTARY_DNN_DATES_INVALID));
    }

    @Test
    void habilitationCannotPrecedeTheIncorporationToTheColegio() {
        NotaryDetails details = NotaryFixtures.completeDetails(today);
        NotaryDetails incoherent = new NotaryDetails(details.person(),
                new NotaryDetails.Bar("12345", today.minusYears(2), true, today.minusDays(5), today.plusYears(1)),
                new NotaryDetails.Dnn("NOT-1234", today.minusYears(3), today.plusYears(1), true),
                details.signature(), details.office(), details.policy());

        assertTrue(NotaryRules.formatProblems(incoherent, null, null, today).contains(NotaryErrorCodes.NOTARY_DNN_DATES_INVALID));
    }

    @Test
    void policyNeedsAPositiveAmountAndAnEndAfterTheStart() {
        NotaryDetails details = NotaryFixtures.completeDetails(today);
        NotaryDetails badPolicy = new NotaryDetails(details.person(), details.bar(), details.dnn(), details.signature(),
                details.office(), new NotaryDetails.Policy("Aseguradora de Prueba", "RC-1", BigDecimal.ZERO.setScale(2),
                PolicyCurrency.CRC, today, today));

        List<String> problems = NotaryRules.formatProblems(badPolicy, null, null, today);

        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_POLICY_AMOUNT_INVALID));
        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_POLICY_DATES_INVALID));
    }

    @Test
    void digitalDeedNeedsADigitalSignature() {
        NotaryDetails details = NotaryFixtures.completeDetails(today);
        NotaryDetails noSignature = new NotaryDetails(details.person(), details.bar(), details.dnn(),
                new NotaryDetails.Signature(false, null), details.office(), details.policy());

        assertTrue(NotaryRules.formatProblems(noSignature, null, null, today)
                .contains(NotaryErrorCodes.NOTARY_DIGITAL_DEED_REQUIRES_SIGNATURE));
    }

    @Test
    void phoneNeedsEightToFifteenDigits() {
        assertTrue(NotaryRules.isPhone("8888-8888"));
        assertTrue(NotaryRules.isPhone("+506 8888 8888"));
        assertFalse(NotaryRules.isPhone("8888"));
        assertFalse(NotaryRules.isPhone("telefono 8888"));
    }

    @Test
    void completeApplicationWithDocumentsCanBeSubmitted() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);

        assertEquals(List.of(), NotaryRules.submissionProblems(application,
                NotaryFixtures.documents(application, DocumentReviewStatus.PENDING), today,
                NotaryFixtures.VERSION, NotaryFixtures.VERSION));
    }

    @Test
    void emptyDraftListsTheMissingFieldsDocumentsDeclarationsAndConsents() {
        NotaryApplication application = NotaryApplication.start(UUID.randomUUID(), "CR");

        List<String> problems = NotaryRules.submissionProblems(application, Map.of(), today,
                NotaryFixtures.VERSION, NotaryFixtures.VERSION);

        assertEquals(NotaryErrorCodes.NOTARY_FIELDS_MISSING, problems.get(0));
        assertTrue(problems.contains("barCardNumber"));
        assertTrue(problems.contains("dnnNotaryCode"));
        assertTrue(problems.contains("policyInsurer"));
        assertTrue(problems.contains("policyValidUntil"));
        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_DECLARATION_REQUIRED));
        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_CONSENT_REQUIRED));
        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_DOCUMENTS_MISSING));
        assertTrue(problems.contains(NotaryDocumentType.LIABILITY_POLICY.name()));
        assertFalse(problems.contains("digitalSignatureExpiresOn"), "not required without a digital signature");
    }

    @Test
    void expiredDatesAreRefusedWhenSubmitting() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        LocalDate later = today.plusYears(1).plusDays(1);

        List<String> problems = NotaryRules.submissionProblems(application,
                NotaryFixtures.documents(application, DocumentReviewStatus.PENDING), later,
                NotaryFixtures.VERSION, NotaryFixtures.VERSION);

        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_DNN_EXPIRED));
        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_BAR_STANDING_EXPIRED));
        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_SIGNATURE_EXPIRED));
        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_POLICY_EXPIRED));
    }

    @Test
    void policyThatHasNotStartedIsRefusedWhenSubmitting() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        NotaryDetails details = NotaryFixtures.completeDetails(today);
        application.applyDetails(new NotaryDetails(details.person(), details.bar(), details.dnn(), details.signature(),
                details.office(), new NotaryDetails.Policy("Aseguradora de Prueba", "RC-1", details.policy().amount(),
                PolicyCurrency.CRC, today.plusDays(3), today.plusYears(1))), null);

        List<String> problems = NotaryRules.submissionProblems(application,
                NotaryFixtures.documents(application, DocumentReviewStatus.PENDING), today,
                NotaryFixtures.VERSION, NotaryFixtures.VERSION);

        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_POLICY_NOT_IN_FORCE));
    }

    @Test
    void outdatedConsentAndRejectedDocumentBlockTheSubmission() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);
        Map<NotaryDocumentType, NotaryDocument> documents = new EnumMap<>(
                NotaryFixtures.documents(application, DocumentReviewStatus.PENDING));
        NotaryDocument rejected = NotaryDocument.attach(application.getId(), NotaryDocumentType.LIABILITY_POLICY,
                UUID.randomUUID(), Instant.now());
        rejected.review(DocumentReviewStatus.REJECTED, "La poliza esta vencida", "admin-1", Instant.now());
        documents.put(NotaryDocumentType.LIABILITY_POLICY, rejected);

        List<String> problems = NotaryRules.submissionProblems(application, documents, today, "2027-01",
                NotaryFixtures.VERSION);

        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_CONSENT_REQUIRED));
        assertTrue(problems.contains(NotaryErrorCodes.NOTARY_DOCUMENT_REJECTED));
        assertTrue(problems.contains(NotaryDocumentType.LIABILITY_POLICY.name()));
    }
}
