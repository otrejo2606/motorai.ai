package ai.motoria.notary.mapper;

import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.notary.domain.ExpiryAlert;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryCredential;
import ai.motoria.notary.domain.NotaryDetails;
import ai.motoria.notary.domain.NotaryDocument;
import ai.motoria.notary.domain.NotaryDocumentType;
import ai.motoria.notary.domain.NotaryStatusChange;
import ai.motoria.notary.dto.AdminNotaryDetailResponse;
import ai.motoria.notary.dto.AdminNotarySummaryResponse;
import ai.motoria.notary.dto.NotaryApplicationResponse;
import ai.motoria.notary.dto.NotaryCredentialResponse;
import ai.motoria.notary.dto.NotaryDocumentResponse;
import ai.motoria.notary.dto.NotaryStatusChangeResponse;
import ai.motoria.notary.dto.OfficeHoursDto;
import org.mapstruct.Mapper;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The responses are assembled by hand (default methods): they combine the aggregate, its documents and values computed
 * for a date (alerts and assignability).
 */
@Mapper(componentModel = "cdi")
public interface NotaryMapper {

    DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    default NotaryApplicationResponse toResponse(NotaryApplication application,
                                                 Map<NotaryDocumentType, NotaryDocument> documents,
                                                 LocalDate today, int warningDays,
                                                 String currentDataConsentVersion, String currentTermsVersion) {
        NotaryDetails.Person person = application.currentPerson();
        NotaryDetails.Bar bar = application.currentBar();
        NotaryDetails.Dnn dnn = application.currentDnn();
        NotaryDetails.Signature signature = application.currentSignature();
        NotaryDetails.Office office = application.currentOffice();
        NotaryDetails.Policy policy = application.currentPolicy();
        List<OfficeHoursDto> hours = office.hours().stream()
                .map(slot -> new OfficeHoursDto(slot.day(), TIME.format(slot.opensAt()), TIME.format(slot.closesAt())))
                .toList();
        return new NotaryApplicationResponse(
                application.getId(),
                application.getStatus(),
                application.getCountryCode(),
                person.fullName(),
                person.idType(),
                application.getIdNumberLast4(),
                person.professionalEmail(),
                person.professionalPhone(),
                bar.cardNumber(),
                bar.admissionDate(),
                bar.standingDeclared(),
                bar.standingCertificateDate(),
                bar.standingValidUntil(),
                dnn.notaryCode(),
                dnn.enabledSince(),
                dnn.certificateExpiresOn(),
                dnn.noSuspensionDeclared(),
                signature.hasDigitalSignature(),
                signature.expiresOn(),
                office.name(),
                office.province(),
                office.canton(),
                office.district(),
                office.address(),
                office.phone(),
                hours,
                office.modalities(),
                office.offersDigitalDeed(),
                office.coverage(),
                policy.insurer(),
                policy.number(),
                policy.amount(),
                policy.currency(),
                policy.validFrom(),
                policy.validUntil(),
                application.getDataConsentVersion(),
                application.getDataConsentAt(),
                application.getTermsVersion(),
                application.getTermsAcceptedAt(),
                application.getDataConsentRevokedAt(),
                application.getDataConsentRevokedVersion(),
                application.getDataConsentRevokedBy(),
                application.getTermsRevokedAt(),
                application.getTermsRevokedVersion(),
                application.getTermsRevokedBy(),
                application.hasConsents(),
                currentDataConsentVersion,
                currentTermsVersion,
                credentials(application, today, warningDays),
                documents(documents),
                application.isAssignable(today),
                application.expiryAlert(today, warningDays),
                application.getEarliestExpiryOn(),
                warningDays,
                application.getSubmittedAt(),
                application.getReviewedAt(),
                application.getDecisionReason(),
                application.getActivatedAt(),
                application.getUpdatedAt());
    }

    default AdminNotarySummaryResponse toSummary(NotaryApplication application, LocalDate today, int warningDays) {
        return new AdminNotarySummaryResponse(
                application.getId(),
                application.getFullName(),
                application.getBarCardNumber(),
                application.getDnnNotaryCode(),
                application.getOfficeName(),
                application.getOfficeProvince(),
                application.getStatus(),
                application.getSubmittedAt(),
                application.getEarliestExpiryOn(),
                application.expiryAlert(today, warningDays),
                application.isAssignable(today),
                application.hasConsents(),
                application.getUpdatedAt());
    }

    default AdminNotaryDetailResponse toAdminDetail(NotaryApplicationResponse application, UUID userId, String idNumber,
                                                    Integer identityRank, OwnershipMatch identityMatch,
                                                    String reviewedBy, List<NotaryStatusChange> history) {
        List<NotaryStatusChangeResponse> changes = history.stream()
                .map(change -> new NotaryStatusChangeResponse(change.getFromStatus(), change.getToStatus(),
                        change.getReason(), change.getCreatedBy(), change.getChangedAt()))
                .toList();
        return new AdminNotaryDetailResponse(application, userId, idNumber, identityRank, identityMatch, reviewedBy,
                changes);
    }

    default List<NotaryCredentialResponse> credentials(NotaryApplication application, LocalDate today, int warningDays) {
        Set<NotaryCredential> required = application.requiredCredentials();
        LocalDate warningLimit = today.plusDays(Math.max(warningDays, 0));
        List<NotaryCredentialResponse> credentials = new ArrayList<>();
        for (NotaryCredential credential : NotaryCredential.values()) {
            LocalDate expiry = application.expiryOf(credential);
            ExpiryAlert alert = ExpiryAlert.NONE;
            if (expiry != null && expiry.isBefore(today)) {
                alert = ExpiryAlert.EXPIRED;
            } else if (expiry != null && !expiry.isAfter(warningLimit)) {
                alert = ExpiryAlert.EXPIRING_SOON;
            }
            credentials.add(new NotaryCredentialResponse(
                    credential,
                    required.contains(credential),
                    application.isVerified(credential),
                    application.verifiedBy(credential),
                    application.verifiedAt(credential),
                    expiry,
                    alert));
        }
        return credentials;
    }

    default List<NotaryDocumentResponse> documents(Map<NotaryDocumentType, NotaryDocument> documents) {
        List<NotaryDocumentResponse> responses = new ArrayList<>();
        for (NotaryDocumentType type : NotaryDocumentType.values()) {
            NotaryDocument document = documents.get(type);
            if (document == null) {
                responses.add(new NotaryDocumentResponse(type, null, null, null, null, null, null));
            } else {
                responses.add(new NotaryDocumentResponse(type, document.getMediaId(), document.getReviewStatus(),
                        document.getRejectionReason(), document.getReviewedBy(), document.getReviewedAt(),
                        document.getUploadedAt()));
            }
        }
        return responses;
    }
}
