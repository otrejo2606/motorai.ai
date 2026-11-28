package ai.motoria.notary.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Data the applicant declares, by section (add-inscripcion-notarios). The service builds it already normalized (trimmed
 * text, upper case codes, amounts with scale 2, lists without repeated values in catalog order), so record equality
 * tells whether a section changed. The identity number travels apart, already protected ({@link ProtectedIdNumber}).
 */
public record NotaryDetails(
        Person person,
        Bar bar,
        Dnn dnn,
        Signature signature,
        Office office,
        Policy policy) {

    public record Person(String fullName, NotaryIdType idType, String professionalEmail, String professionalPhone) {
    }

    /** Colegio de Abogados y Abogadas de Costa Rica. */
    public record Bar(String cardNumber, LocalDate admissionDate, boolean standingDeclared,
                      LocalDate standingCertificateDate, LocalDate standingValidUntil) {
    }

    /** Direccion Nacional de Notariado. */
    public record Dnn(String notaryCode, LocalDate enabledSince, LocalDate certificateExpiresOn,
                      boolean noSuspensionDeclared) {
    }

    /** BCCR certified digital signature; expiresOn is null when the notary has none. */
    public record Signature(boolean hasDigitalSignature, LocalDate expiresOn) {
    }

    public record Office(String name, Province province, String canton, String district, String address, String phone,
                         List<OfficeHours> hours, List<ServiceModality> modalities, boolean offersDigitalDeed,
                         List<Province> coverage) {

        public Office {
            hours = hours == null ? List.of() : List.copyOf(hours);
            modalities = modalities == null ? List.of() : List.copyOf(modalities);
            coverage = coverage == null ? List.of() : List.copyOf(coverage);
        }
    }

    /** Professional civil liability policy. */
    public record Policy(String insurer, String number, BigDecimal amount, PolicyCurrency currency,
                         LocalDate validFrom, LocalDate validUntil) {
    }
}
