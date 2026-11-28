package ai.motoria.notary.domain;

import ai.motoria.notary.exception.NotaryErrorCodes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validation rules of the application (add-inscripcion-notarios, design D7), without framework dependencies so they are
 * unit tested directly. {@link #formatProblems} runs on every save (a draft may be incomplete but never malformed or
 * incoherent); {@link #submissionProblems} runs on submit (complete, in force, declarations, consents and documents).
 */
public final class NotaryRules {

    /** Carne of the Colegio de Abogados y Abogadas de Costa Rica: digits only. */
    static final Pattern BAR_CARD = Pattern.compile("[0-9]{1,6}");
    /** Registration code before the DNN (format to confirm with the DNN, design D7): letters, digits and dashes. */
    static final Pattern DNN_CODE = Pattern.compile("[A-Z0-9][A-Z0-9-]{0,19}");
    static final Pattern PHONE = Pattern.compile("[+]?[0-9 ()-]{8,25}");
    static final Pattern POLICY_NUMBER = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 /.-]{0,59}");
    static final int MIN_PHONE_DIGITS = 8;
    static final int MAX_PHONE_DIGITS = 15;
    static final BigDecimal MAX_POLICY_AMOUNT = new BigDecimal("9999999999999.99");

    private NotaryRules() {
    }

    /**
     * @param idNumber the new identity number already normalized (letters and digits only), or null when it is kept
     * @return the problem codes, without repetitions, in a stable order; empty when the data can be saved
     */
    public static List<String> formatProblems(NotaryDetails details, NotaryIdType idType, String idNumber, LocalDate today) {
        Set<String> problems = new LinkedHashSet<>();

        if (idNumber != null) {
            if (idType == null) {
                problems.add(NotaryErrorCodes.NOTARY_ID_TYPE_REQUIRED);
            } else if (!idType.accepts(idNumber)) {
                problems.add(NotaryErrorCodes.NOTARY_ID_NUMBER_INVALID);
            }
        }
        if (!isPhone(details.person().professionalPhone()) || !isPhone(details.office().phone())) {
            problems.add(NotaryErrorCodes.NOTARY_PHONE_INVALID);
        }

        NotaryDetails.Bar bar = details.bar();
        if (bar.cardNumber() != null && !BAR_CARD.matcher(bar.cardNumber()).matches()) {
            problems.add(NotaryErrorCodes.NOTARY_BAR_CARD_INVALID);
        }
        if (bar.admissionDate() != null && bar.admissionDate().isAfter(today)) {
            problems.add(NotaryErrorCodes.NOTARY_BAR_ADMISSION_DATE_INVALID);
        }
        if (bar.standingCertificateDate() != null && bar.standingCertificateDate().isAfter(today)) {
            problems.add(NotaryErrorCodes.NOTARY_BAR_STANDING_DATES_INVALID);
        }
        if (bar.standingCertificateDate() != null && bar.standingValidUntil() != null
                && bar.standingValidUntil().isBefore(bar.standingCertificateDate())) {
            problems.add(NotaryErrorCodes.NOTARY_BAR_STANDING_DATES_INVALID);
        }

        NotaryDetails.Dnn dnn = details.dnn();
        if (dnn.notaryCode() != null && !DNN_CODE.matcher(dnn.notaryCode()).matches()) {
            problems.add(NotaryErrorCodes.NOTARY_DNN_CODE_INVALID);
        }
        if (dnn.enabledSince() != null && dnn.enabledSince().isAfter(today)) {
            problems.add(NotaryErrorCodes.NOTARY_DNN_DATES_INVALID);
        }
        if (dnn.enabledSince() != null && dnn.certificateExpiresOn() != null
                && !dnn.certificateExpiresOn().isAfter(dnn.enabledSince())) {
            problems.add(NotaryErrorCodes.NOTARY_DNN_DATES_INVALID);
        }
        // A notary is a lawyer first: the habilitation cannot precede the incorporation to the Colegio.
        if (dnn.enabledSince() != null && bar.admissionDate() != null && dnn.enabledSince().isBefore(bar.admissionDate())) {
            problems.add(NotaryErrorCodes.NOTARY_DNN_DATES_INVALID);
        }

        if (details.office().offersDigitalDeed() && !details.signature().hasDigitalSignature()) {
            problems.add(NotaryErrorCodes.NOTARY_DIGITAL_DEED_REQUIRES_SIGNATURE);
        }
        for (OfficeHours hours : details.office().hours()) {
            if (!hours.isValidRange()) {
                problems.add(NotaryErrorCodes.NOTARY_OFFICE_HOURS_INVALID);
            }
        }

        NotaryDetails.Policy policy = details.policy();
        if (policy.amount() != null
                && (policy.amount().signum() <= 0 || policy.amount().compareTo(MAX_POLICY_AMOUNT) > 0)) {
            problems.add(NotaryErrorCodes.NOTARY_POLICY_AMOUNT_INVALID);
        }
        if (policy.number() != null && !POLICY_NUMBER.matcher(policy.number()).matches()) {
            problems.add(NotaryErrorCodes.NOTARY_POLICY_NUMBER_INVALID);
        }
        if (policy.validFrom() != null && policy.validUntil() != null && !policy.validUntil().isAfter(policy.validFrom())) {
            problems.add(NotaryErrorCodes.NOTARY_POLICY_DATES_INVALID);
        }
        return new ArrayList<>(problems);
    }

    /**
     * Everything that prevents the submission. Each group starts with its code; NOTARY_FIELDS_MISSING is followed by the
     * field names, NOTARY_DOCUMENTS_MISSING and NOTARY_DOCUMENT_REJECTED by the document types.
     */
    public static List<String> submissionProblems(NotaryApplication application,
                                                  Map<NotaryDocumentType, NotaryDocument> documents,
                                                  LocalDate today, String dataConsentVersion, String termsVersion) {
        List<String> problems = new ArrayList<>();
        NotaryDetails.Person person = application.currentPerson();
        NotaryDetails.Bar bar = application.currentBar();
        NotaryDetails.Dnn dnn = application.currentDnn();
        NotaryDetails.Signature signature = application.currentSignature();
        NotaryDetails.Office office = application.currentOffice();
        NotaryDetails.Policy policy = application.currentPolicy();

        List<String> missing = new ArrayList<>();
        requireText(missing, "fullName", person.fullName());
        requireValue(missing, "idType", person.idType());
        requireText(missing, "idNumber", application.getIdNumberHash());
        requireText(missing, "professionalEmail", person.professionalEmail());
        requireText(missing, "professionalPhone", person.professionalPhone());
        requireText(missing, "barCardNumber", bar.cardNumber());
        requireValue(missing, "barAdmissionDate", bar.admissionDate());
        requireValue(missing, "barStandingCertificateDate", bar.standingCertificateDate());
        requireValue(missing, "barStandingValidUntil", bar.standingValidUntil());
        requireText(missing, "dnnNotaryCode", dnn.notaryCode());
        requireValue(missing, "dnnEnabledSince", dnn.enabledSince());
        requireValue(missing, "dnnCertificateExpiresOn", dnn.certificateExpiresOn());
        if (signature.hasDigitalSignature()) {
            requireValue(missing, "digitalSignatureExpiresOn", signature.expiresOn());
        }
        requireValue(missing, "officeProvince", office.province());
        requireText(missing, "officeCanton", office.canton());
        requireText(missing, "officeDistrict", office.district());
        requireText(missing, "officeAddress", office.address());
        requireText(missing, "officePhone", office.phone());
        if (office.hours().isEmpty()) {
            missing.add("officeHours");
        }
        if (office.modalities().isEmpty()) {
            missing.add("serviceModalities");
        }
        if (office.coverage().isEmpty()) {
            missing.add("coverageProvinces");
        }
        requireText(missing, "policyInsurer", policy.insurer());
        requireText(missing, "policyNumber", policy.number());
        requireValue(missing, "policyAmount", policy.amount());
        requireValue(missing, "policyCurrency", policy.currency());
        requireValue(missing, "policyValidFrom", policy.validFrom());
        requireValue(missing, "policyValidUntil", policy.validUntil());
        if (!missing.isEmpty()) {
            problems.add(NotaryErrorCodes.NOTARY_FIELDS_MISSING);
            problems.addAll(missing);
        }

        if (!bar.standingDeclared() || !dnn.noSuspensionDeclared()) {
            problems.add(NotaryErrorCodes.NOTARY_DECLARATION_REQUIRED);
        }
        if (!application.hasCurrentConsents(dataConsentVersion, termsVersion)) {
            problems.add(NotaryErrorCodes.NOTARY_CONSENT_REQUIRED);
        }

        // "Not in the past when submitting": an end date equal to today is still in force.
        if (bar.standingValidUntil() != null && bar.standingValidUntil().isBefore(today)) {
            problems.add(NotaryErrorCodes.NOTARY_BAR_STANDING_EXPIRED);
        }
        if (dnn.certificateExpiresOn() != null && dnn.certificateExpiresOn().isBefore(today)) {
            problems.add(NotaryErrorCodes.NOTARY_DNN_EXPIRED);
        }
        if (signature.hasDigitalSignature() && signature.expiresOn() != null && signature.expiresOn().isBefore(today)) {
            problems.add(NotaryErrorCodes.NOTARY_SIGNATURE_EXPIRED);
        }
        if (policy.validUntil() != null && policy.validUntil().isBefore(today)) {
            problems.add(NotaryErrorCodes.NOTARY_POLICY_EXPIRED);
        }
        if (policy.validFrom() != null && policy.validFrom().isAfter(today)) {
            problems.add(NotaryErrorCodes.NOTARY_POLICY_NOT_IN_FORCE);
        }

        List<String> missingDocuments = new ArrayList<>();
        List<String> rejectedDocuments = new ArrayList<>();
        for (NotaryDocumentType type : NotaryDocumentType.values()) {
            NotaryDocument document = documents.get(type);
            if (document == null) {
                missingDocuments.add(type.name());
            } else if (document.getReviewStatus() == DocumentReviewStatus.REJECTED) {
                rejectedDocuments.add(type.name());
            }
        }
        if (!missingDocuments.isEmpty()) {
            problems.add(NotaryErrorCodes.NOTARY_DOCUMENTS_MISSING);
            problems.addAll(missingDocuments);
        }
        if (!rejectedDocuments.isEmpty()) {
            problems.add(NotaryErrorCodes.NOTARY_DOCUMENT_REJECTED);
            problems.addAll(rejectedDocuments);
        }
        return problems;
    }

    static boolean isPhone(String phone) {
        if (phone == null) {
            return true;
        }
        if (!PHONE.matcher(phone).matches()) {
            return false;
        }
        long digits = phone.chars().filter(character -> character >= '0' && character <= '9').count();
        return digits >= MIN_PHONE_DIGITS && digits <= MAX_PHONE_DIGITS;
    }

    private static void requireText(List<String> missing, String field, String value) {
        if (value == null || value.isBlank()) {
            missing.add(field);
        }
    }

    private static void requireValue(List<String> missing, String field, Object value) {
        if (value == null) {
            missing.add(field);
        }
    }
}
