package ai.motoria.notary.dto;

import ai.motoria.notary.domain.ExpiryAlert;
import ai.motoria.notary.domain.NotaryStatus;
import ai.motoria.notary.domain.Province;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Row of the backoffice queue. No identity number, e-mail or phone.
 */
public record AdminNotarySummaryResponse(
        UUID id,
        String fullName,
        String barCardNumber,
        String dnnNotaryCode,
        String officeName,
        Province officeProvince,
        NotaryStatus status,
        Instant submittedAt,
        LocalDate earliestExpiryOn,
        ExpiryAlert expiryAlert,
        boolean assignable,
        boolean consentsInForce,
        Instant updatedAt) {
}
