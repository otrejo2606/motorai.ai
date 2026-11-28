package ai.motoria.notary.dto;

import ai.motoria.notary.domain.NotaryIdType;
import ai.motoria.notary.domain.PolicyCurrency;
import ai.motoria.notary.domain.Province;
import ai.motoria.notary.domain.ServiceModality;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Draft of the application (PUT /notary/application). Every field is optional while drafting; the submission checks
 * completeness. {@code idNumber} null keeps the stored number (it is never returned in clear to the applicant).
 * {@code dataConsent} and {@code termsAccepted} accept the texts in force (Ley 8968 and allied notary terms).
 */
public record NotaryApplicationRequest(
        @Size(max = 200) String fullName,
        NotaryIdType idType,
        @Size(max = 20) String idNumber,
        @Email @Size(max = 254) String professionalEmail,
        @Size(max = 30) String professionalPhone,
        @Size(max = 10) String barCardNumber,
        LocalDate barAdmissionDate,
        Boolean barStandingDeclared,
        LocalDate barStandingCertificateDate,
        LocalDate barStandingValidUntil,
        @Size(max = 20) String dnnNotaryCode,
        LocalDate dnnEnabledSince,
        LocalDate dnnCertificateExpiresOn,
        Boolean dnnNoSuspensionDeclared,
        Boolean digitalSignature,
        LocalDate digitalSignatureExpiresOn,
        @Size(max = 150) String officeName,
        Province officeProvince,
        @Size(max = 80) String officeCanton,
        @Size(max = 80) String officeDistrict,
        @Size(max = 500) String officeAddress,
        @Size(max = 30) String officePhone,
        @Size(max = 21) List<@Valid OfficeHoursDto> officeHours,
        @Size(max = 3) List<ServiceModality> serviceModalities,
        Boolean offersDigitalDeed,
        @Size(max = 7) List<Province> coverageProvinces,
        @Size(max = 120) String policyInsurer,
        @Size(max = 60) String policyNumber,
        @Digits(integer = 13, fraction = 2) BigDecimal policyAmount,
        PolicyCurrency policyCurrency,
        LocalDate policyValidFrom,
        LocalDate policyValidUntil,
        Boolean dataConsent,
        Boolean termsAccepted) {
}
