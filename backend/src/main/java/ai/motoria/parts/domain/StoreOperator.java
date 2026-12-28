package ai.motoria.parts.domain;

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
 * A person who answers for one store (add-marketplace-accesorios). They also need the STORE role in Keycloak; a person
 * belongs to one store at most.
 */
@Entity
@Table(name = "store_operator", schema = "parts")
public class StoreOperator {

    @EmbeddedId
    private Key key;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StoreOperator() {
    }

    public StoreOperator(UUID storeId, UUID userId, Instant now) {
        this.key = new Key(storeId, userId);
        this.createdAt = now;
    }

    public UUID getStoreId() {
        return key.storeId;
    }

    public UUID getUserId() {
        return key.userId;
    }

    @Embeddable
    public static class Key implements Serializable {

        @Column(name = "store_id", nullable = false)
        private UUID storeId;

        @Column(name = "user_id", nullable = false)
        private UUID userId;

        protected Key() {
        }

        public Key(UUID storeId, UUID userId) {
            this.storeId = storeId;
            this.userId = userId;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(storeId, key.storeId) && Objects.equals(userId, key.userId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(storeId, userId);
        }
    }
}
