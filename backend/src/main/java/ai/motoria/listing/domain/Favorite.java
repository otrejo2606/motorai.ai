package ai.motoria.listing.domain;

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
 * A listing a person saved (add-captacion-mercado D3).
 */
@Entity
@Table(name = "favorite", schema = "listing")
public class Favorite {

    @EmbeddedId
    private Key id;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Favorite() {
    }

    public static Favorite of(UUID userId, UUID listingId, Instant now) {
        Favorite favorite = new Favorite();
        favorite.id = new Key(userId, listingId);
        favorite.createdAt = now;
        return favorite;
    }

    public Key getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Embeddable
    public static class Key implements Serializable {

        @Column(name = "user_id", nullable = false)
        private UUID userId;

        @Column(name = "listing_id", nullable = false)
        private UUID listingId;

        protected Key() {
        }

        public Key(UUID userId, UUID listingId) {
            this.userId = userId;
            this.listingId = listingId;
        }

        public UUID getUserId() {
            return userId;
        }

        public UUID getListingId() {
            return listingId;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(userId, key.userId) && Objects.equals(listingId, key.listingId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, listingId);
        }
    }
}
