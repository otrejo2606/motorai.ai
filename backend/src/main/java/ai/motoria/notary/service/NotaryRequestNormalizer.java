package ai.motoria.notary.service;

import ai.motoria.common.security.IdNumberHasher;
import ai.motoria.notary.domain.NotaryDetails;
import ai.motoria.notary.domain.OfficeHours;
import ai.motoria.notary.domain.Province;
import ai.motoria.notary.domain.ServiceModality;
import ai.motoria.notary.dto.NotaryApplicationRequest;
import ai.motoria.notary.dto.OfficeHoursDto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Turns the request into normalized details: trimmed text (blank is null), upper case DNN code, lower case e-mail,
 * amounts with scale 2, slots sorted by day and time, catalog lists without repetitions in catalog order. With a stable
 * form, record equality tells whether a section changed (design D3).
 */
final class NotaryRequestNormalizer {

    private NotaryRequestNormalizer() {
    }

    static NotaryDetails toDetails(NotaryApplicationRequest request) {
        boolean hasSignature = Boolean.TRUE.equals(request.digitalSignature());
        return new NotaryDetails(
                new NotaryDetails.Person(
                        name(request.fullName()),
                        request.idType(),
                        email(request.professionalEmail()),
                        text(request.professionalPhone())),
                new NotaryDetails.Bar(
                        text(request.barCardNumber()),
                        request.barAdmissionDate(),
                        Boolean.TRUE.equals(request.barStandingDeclared()),
                        request.barStandingCertificateDate(),
                        request.barStandingValidUntil()),
                new NotaryDetails.Dnn(
                        upper(request.dnnNotaryCode()),
                        request.dnnEnabledSince(),
                        request.dnnCertificateExpiresOn(),
                        Boolean.TRUE.equals(request.dnnNoSuspensionDeclared())),
                new NotaryDetails.Signature(hasSignature, hasSignature ? request.digitalSignatureExpiresOn() : null),
                new NotaryDetails.Office(
                        text(request.officeName()),
                        request.officeProvince(),
                        text(request.officeCanton()),
                        text(request.officeDistrict()),
                        text(request.officeAddress()),
                        text(request.officePhone()),
                        hours(request.officeHours()),
                        modalities(request.serviceModalities()),
                        Boolean.TRUE.equals(request.offersDigitalDeed()),
                        provinces(request.coverageProvinces())),
                new NotaryDetails.Policy(
                        text(request.policyInsurer()),
                        text(request.policyNumber()),
                        amount(request.policyAmount()),
                        request.policyCurrency(),
                        request.policyValidFrom(),
                        request.policyValidUntil()));
    }

    /**
     * @return the identity number with letters and digits only, or null when none was sent
     */
    static String idNumber(String value) {
        if (value == null) {
            return null;
        }
        String normalized = IdNumberHasher.normalize(value);
        return normalized.isEmpty() ? null : normalized;
    }

    static String text(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String name(String value) {
        String trimmed = text(value);
        return trimmed == null ? null : String.join(" ", trimmed.split(" +"));
    }

    private static String email(String value) {
        String trimmed = text(value);
        return trimmed == null ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    private static String upper(String value) {
        String trimmed = text(value);
        return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
    }

    private static BigDecimal amount(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static List<OfficeHours> hours(List<OfficeHoursDto> values) {
        if (values == null) {
            return List.of();
        }
        Set<OfficeHours> unique = new LinkedHashSet<>();
        for (OfficeHoursDto value : values) {
            if (value != null && value.day() != null && value.opensAt() != null && value.closesAt() != null) {
                unique.add(new OfficeHours(value.day(), LocalTime.parse(value.opensAt()), LocalTime.parse(value.closesAt())));
            }
        }
        List<OfficeHours> sorted = new ArrayList<>(unique);
        sorted.sort(Comparator.comparing(OfficeHours::day).thenComparing(OfficeHours::opensAt));
        return sorted;
    }

    private static List<ServiceModality> modalities(List<ServiceModality> values) {
        List<ServiceModality> result = new ArrayList<>();
        if (values != null) {
            for (ServiceModality modality : ServiceModality.values()) {
                if (values.contains(modality)) {
                    result.add(modality);
                }
            }
        }
        return result;
    }

    private static List<Province> provinces(List<Province> values) {
        List<Province> result = new ArrayList<>();
        if (values != null) {
            for (Province province : Province.values()) {
                if (values.contains(province)) {
                    result.add(province);
                }
            }
        }
        return result;
    }
}
