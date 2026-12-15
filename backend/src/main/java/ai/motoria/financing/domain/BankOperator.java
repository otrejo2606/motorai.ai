package ai.motoria.financing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A person who answers credit requests for one bank (add-estudio-crediticio D1). They also need the BANK role in
 * Keycloak; a person belongs to one bank at most.
 */
@Entity
@Table(name = "bank_operator", schema = "financing")
public class BankOperator {

    @EmbeddedId
    private Key key;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BankOperator() {
    }

    public BankOperator(UUID bankId, UUID userId, Instant now) {
        this.key = new Key(bankId, userId);
        this.createdAt = now;
    }

    public UUID getBankId() {
        return key.bankId;
    }

    public UUID getUserId() {
        return key.userId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Embeddable
    public static class Key implements Serializable {

        @Column(name = "bank_id", nullable = false)
        private UUID bankId;

        @Column(name = "user_id", nullable = false)
        private UUID userId;

        protected Key() {
        }

        public Key(UUID bankId, UUID userId) {
            this.bankId = bankId;
            this.userId = userId;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(bankId, key.bankId) && Objects.equals(userId, key.userId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(bankId, userId);
        }
    }
}
