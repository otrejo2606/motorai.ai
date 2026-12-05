package ai.motoria.partner.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/**
 * Person who captures photos for a partner. The Keycloak role PARTNER is assigned in Keycloak (owner gate); the backend
 * also requires an active operator row for the partner of the appointment.
 */
@Entity
@Table(name = "partner_operator", schema = "partner")
public class PartnerOperator extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "partner_id", nullable = false)
    private UUID partnerId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected PartnerOperator() {
    }

    public static PartnerOperator create(UUID partnerId, UUID userId) {
        PartnerOperator operator = new PartnerOperator();
        operator.id = UUID.randomUUID();
        operator.partnerId = Objects.requireNonNull(partnerId);
        operator.userId = Objects.requireNonNull(userId);
        operator.active = true;
        return operator;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isActive() {
        return active;
    }
}
