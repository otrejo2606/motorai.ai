package ai.motoria.assistedsale.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * A buyer Motoria introduced to the seller (minimum data: name, phone and date). A documented previous contact of the
 * seller is kept for the record but never attributable.
 */
@Entity
@Table(name = "lead", schema = "assisted_sale")
public class AssistedSaleLead extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "introduced_on", nullable = false)
    private LocalDate introducedOn;

    @Column(name = "prior_contact", nullable = false)
    private boolean priorContact;

    @Column(name = "note", length = 300)
    private String note;

    protected AssistedSaleLead() {
    }

    public static AssistedSaleLead of(UUID requestId, String name, String phone, LocalDate introducedOn,
                                      boolean priorContact, String note) {
        AssistedSaleLead lead = new AssistedSaleLead();
        lead.id = UUID.randomUUID();
        lead.requestId = Objects.requireNonNull(requestId);
        lead.name = Objects.requireNonNull(name);
        lead.phone = Objects.requireNonNull(phone);
        lead.introducedOn = Objects.requireNonNull(introducedOn);
        lead.priorContact = priorContact;
        lead.note = note == null || note.isBlank() ? null : note.strip();
        return lead;
    }

    /**
     * Whether a closing on {@code closedOn} is attributable to this buyer: introduced by Motoria (not a previous contact),
     * on or before the closing, and the closing within {@code attributionDays} of the introduction.
     */
    public boolean attributableOn(LocalDate closedOn, int attributionDays) {
        return !priorContact && !closedOn.isBefore(introducedOn)
                && !closedOn.isAfter(introducedOn.plusDays(attributionDays));
    }

    public UUID getId() {
        return id;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public LocalDate getIntroducedOn() {
        return introducedOn;
    }

    public boolean isPriorContact() {
        return priorContact;
    }

    public String getNote() {
        return note;
    }
}
