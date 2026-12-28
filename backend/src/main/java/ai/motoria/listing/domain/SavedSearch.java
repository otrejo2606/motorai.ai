package ai.motoria.listing.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/**
 * A search a person keeps to hear about new matches (add-captacion-mercado D4). {@code params} is the JSON of the
 * public search parameters, already checked by the search parser.
 */
@Entity
@Table(name = "saved_search", schema = "listing")
public class SavedSearch extends AuditableEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "params", nullable = false, length = 4000)
    private String params;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "last_checked_at", nullable = false)
    private Instant lastCheckedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected SavedSearch() {
    }

    public static SavedSearch create(UUID userId, String name, String params, Instant now) {
        SavedSearch search = new SavedSearch();
        search.id = UUID.randomUUID();
        search.userId = userId;
        search.name = name;
        search.params = params;
        search.active = true;
        search.lastCheckedAt = now;
        return search;
    }

    public void rename(String newName) {
        this.name = newName;
    }

    public void setActive(boolean active, Instant now) {
        if (active && !this.active) {
            // Reactivated: only listings published from now on are news.
            this.lastCheckedAt = now;
        }
        this.active = active;
    }

    public void checked(Instant now) {
        this.lastCheckedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getParams() {
        return params;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getLastCheckedAt() {
        return lastCheckedAt;
    }
}
