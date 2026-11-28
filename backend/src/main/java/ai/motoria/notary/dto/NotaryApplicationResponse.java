package ai.motoria.notary.dto;

import ai.motoria.notary.domain.ExpiryAlert;
import ai.motoria.notary.domain.NotaryIdType;
import ai.motoria.notary.domain.NotaryStatus;
import ai.motoria.notary.domain.PolicyCurrency;
import ai.motoria.notary.domain.Province;
import ai.motoria.notary.domain.ServiceModality;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The application as the applicant sees it (and the base of the ADMIN detail). The identity number is only shown by its
 * last 4 digits. {@code currentDataConsentVersion} and {@code currentTermsVersion} are the versions in force: when they
 * differ from the accepted ones the applicant must accept again. {@code consentsInForce} is false when a consent was
 * never given or was withdrawn ({@code *Revoked*}: when, version and user of the last withdrawal, design D13).
 */
public record NotaryApplicationResponse(
        UUID id,
        NotaryStatus status,
        String countryCode,
        String fullName,
        NotaryIdType idType,
        String idNumberLast4,
        String professionalEmail,
        String professionalPhone,
        String barCardNumber,
        LocalDate barAdmissionDate,
        boolean barStandingDeclared,
        LocalDate barStandingCertificateDate,
        LocalDate barStandingValidUntil,
        String dnnNotaryCode,
        LocalDate dnnEnabledSince,
        LocalDate dnnCertificateExpiresOn,
        boolean dnnNoSuspensionDeclared,
        boolean digitalSignature,
        LocalDate digitalSignatureExpiresOn,
        String officeName,
        Province officeProvince,
        String officeCanton,
        String officeDistrict,
        String officeAddress,
        String officePhone,
        List<OfficeHoursDto> officeHours,
        List<ServiceModality> serviceModalities,
        boolean offersDigitalDeed,
        List<Province> coverageProvinces,
        String policyInsurer,
        String policyNumber,
        BigDecimal policyAmount,
        PolicyCurrency policyCurrency,
        LocalDate policyValidFrom,
        LocalDate policyValidUntil,
        String dataConsentVersion,
        Instant dataConsentAt,
        String termsVersion,
        Instant termsAcceptedAt,
        Instant dataConsentRevokedAt,
        String dataConsentRevokedVersion,
        String dataConsentRevokedBy,
        Instant termsRevokedAt,
        String termsRevokedVersion,
        String termsRevokedBy,
        boolean consentsInForce,
        String currentDataConsentVersion,
        String currentTermsVersion,
        List<NotaryCredentialResponse> credentials,
        List<NotaryDocumentResponse> documents,
        boolean assignable,
        ExpiryAlert expiryAlert,
        LocalDate earliestExpiryOn,
        int expiryWarningDays,
        Instant submittedAt,
        Instant reviewedAt,
        String decisionReason,
        Instant activatedAt,
        Instant updatedAt) {
}
