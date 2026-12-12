package ai.motoria.vehicle.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * "Que Motoria lo obtenga": task for a backoffice operator to buy and upload the registry report.
 */
@Entity
@Table(name = "registry_request", schema = "vehicle")
public class RegistryRequest extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "requested_by", nullable = false)
    private UUID requestedBy;

    @Column(name = "accepted_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal acceptedFee;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RegistryRequestStatus status;

    @Column(name = "document_media_id")
    private UUID documentMediaId;

    @Column(name = "fulfilled_by", length = 255)
    private String fulfilledBy;

    @Column(name = "fulfilled_at")
    private Instant fulfilledAt;

    @Column(name = "charge_id")
    private UUID chargeId;

    protected RegistryRequest() {
    }

    public static RegistryRequest open(UUID vehicleId, UUID requestedBy, BigDecimal acceptedFee, String currency) {
        RegistryRequest request = new RegistryRequest();
        request.id = UUID.randomUUID();
        request.vehicleId = Objects.requireNonNull(vehicleId);
        request.requestedBy = Objects.requireNonNull(requestedBy);
        request.acceptedFee = Objects.requireNonNull(acceptedFee);
        request.currency = Objects.requireNonNull(currency);
        request.status = RegistryRequestStatus.PENDING;
        return request;
    }

    /** A request whose fee must be paid before it reaches the backoffice (add-cobros-motoria). */
    public static RegistryRequest openAwaitingPayment(UUID vehicleId, UUID requestedBy, BigDecimal fee, String currency) {
        RegistryRequest request = open(vehicleId, requestedBy, fee, currency);
        request.status = RegistryRequestStatus.AWAITING_PAYMENT;
        return request;
    }

    public void attachCharge(UUID chargeId) {
        if (status != RegistryRequestStatus.AWAITING_PAYMENT || this.chargeId != null) {
            throw new IllegalStateException("Cannot attach a charge to a request in status " + status);
        }
        this.chargeId = Objects.requireNonNull(chargeId);
    }

    /** @return false if the request no longer waits for this charge */
    public boolean markPaid(UUID paidCharge) {
        if (status != RegistryRequestStatus.AWAITING_PAYMENT || !paidCharge.equals(chargeId)) {
            return false;
        }
        status = RegistryRequestStatus.PENDING;
        return true;
    }

    public void cancelUnpaid(UUID unpaidCharge) {
        if (status == RegistryRequestStatus.AWAITING_PAYMENT && unpaidCharge.equals(chargeId)) {
            status = RegistryRequestStatus.CANCELLED;
        }
    }

    public void fulfill(UUID documentMediaId, String operator, Instant now) {
        if (status != RegistryRequestStatus.PENDING) {
            throw new IllegalStateException("Registry request must be PENDING but was " + status);
        }
        this.documentMediaId = Objects.requireNonNull(documentMediaId);
        this.fulfilledBy = Objects.requireNonNull(operator);
        this.fulfilledAt = now;
        this.status = RegistryRequestStatus.FULFILLED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public UUID getRequestedBy() {
        return requestedBy;
    }

    public BigDecimal getAcceptedFee() {
        return acceptedFee;
    }

    public String getCurrency() {
        return currency;
    }

    public RegistryRequestStatus getStatus() {
        return status;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public UUID getDocumentMediaId() {
        return documentMediaId;
    }

    public String getFulfilledBy() {
        return fulfilledBy;
    }

    public Instant getFulfilledAt() {
        return fulfilledAt;
    }
}
