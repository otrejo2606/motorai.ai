package ai.motoria.notary;

import ai.motoria.notary.domain.DocumentReviewStatus;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryDetails;
import ai.motoria.notary.domain.NotaryDocument;
import ai.motoria.notary.domain.NotaryDocumentType;
import ai.motoria.notary.domain.NotaryIdType;
import ai.motoria.notary.domain.OfficeHours;
import ai.motoria.notary.domain.PolicyCurrency;
import ai.motoria.notary.domain.ProtectedIdNumber;
import ai.motoria.notary.domain.Province;
import ai.motoria.notary.domain.ServiceModality;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Test data of the notary module (add-inscripcion-notarios). Fictitious values only.
 */
public final class NotaryFixtures {

    public static final String VERSION = "2026-11";

    private NotaryFixtures() {
    }

    /** Complete and in force on {@code today}: every expiry one year later, the policy started a month ago. */
    public static NotaryDetails completeDetails(LocalDate today) {
        return new NotaryDetails(
                new NotaryDetails.Person("Ana Lucia Mora Solis", NotaryIdType.NATIONAL_ID, "notaria@example.com",
                        "+506 2222-3333"),
                new NotaryDetails.Bar("12345", today.minusYears(10), true, today.minusDays(5), today.plusYears(1)),
                new NotaryDetails.Dnn("NOT-1234", today.minusYears(5), today.plusYears(1), true),
                new NotaryDetails.Signature(true, today.plusYears(1)),
                new NotaryDetails.Office("Notaria Mora", Province.SAN_JOSE, "Montes de Oca", "San Pedro",
                        "100 metros norte de la iglesia", "2222-4444",
                        List.of(new OfficeHours(DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(17, 0))),
                        List.of(ServiceModality.OFFICE, ServiceModality.MOTORIA_POINT), true,
                        List.of(Province.SAN_JOSE, Province.HEREDIA)),
                new NotaryDetails.Policy("Aseguradora de Prueba", "RC-2026-001", new BigDecimal("50000000.00"),
                        PolicyCurrency.CRC, today.minusMonths(1), today.plusYears(1)));
    }

    public static ProtectedIdNumber protectedId() {
        return new ProtectedIdNumber("v1:cipher", "hash-1", "0567");
    }

    /** A draft with complete details and the current consents. */
    public static NotaryApplication completeDraft(LocalDate today) {
        NotaryApplication application = NotaryApplication.start(UUID.randomUUID(), "CR");
        application.applyDetails(completeDetails(today), protectedId());
        application.recordConsents(true, VERSION, true, VERSION, "applicant-1", Instant.now());
        return application;
    }

    public static Map<NotaryDocumentType, NotaryDocument> documents(NotaryApplication application,
                                                                    DocumentReviewStatus status) {
        Map<NotaryDocumentType, NotaryDocument> documents = new EnumMap<>(NotaryDocumentType.class);
        for (NotaryDocumentType type : NotaryDocumentType.values()) {
            NotaryDocument document = NotaryDocument.attach(application.getId(), type, UUID.randomUUID(), Instant.now());
            if (status != DocumentReviewStatus.PENDING) {
                document.review(status, status == DocumentReviewStatus.REJECTED ? "Ilegible" : null, "admin-1",
                        Instant.now());
            }
            documents.put(type, document);
        }
        return documents;
    }
}
