package ai.motoria.notary.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/**
 * Template of a deed with variables such as {@code {{vendedor.nombre}}} (add-modulo-notarios D8): global (backoffice,
 * no owner) or of one notary. The body is restricted Markdown, never HTML.
 */
@Entity
@Table(name = "deed_template", schema = "notary")
public class DeedTemplate extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "body", nullable = false)
    private String body;

    @Column(name = "owner_user_id", updatable = false)
    private UUID ownerUserId;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "revision", nullable = false)
    private int revision;

    protected DeedTemplate() {
    }

    public static DeedTemplate create(String countryCode, String name, String description, String body, UUID owner) {
        DeedTemplate template = new DeedTemplate();
        template.id = UUID.randomUUID();
        template.countryCode = Objects.requireNonNull(countryCode);
        template.ownerUserId = owner;
        template.active = true;
        template.revision = 1;
        template.name = name;
        template.description = description;
        template.body = body;
        return template;
    }

    public void update(String newName, String newDescription, String newBody, boolean isActive) {
        if (!Objects.equals(body, newBody)) {
            revision++;
        }
        this.name = newName;
        this.description = newDescription;
        this.body = newBody;
        this.active = isActive;
    }

    public boolean isGlobal() {
        return ownerUserId == null;
    }

    public UUID getId() {
        return id;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getBody() {
        return body;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public boolean isActive() {
        return active;
    }

    public int getRevision() {
        return revision;
    }
}
