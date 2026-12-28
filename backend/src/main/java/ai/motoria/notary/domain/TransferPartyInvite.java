package ai.motoria.notary.domain;

import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.common.persistence.AuditableEntity;
import ai.motoria.notary.exception.TransferErrorCodes;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A party of an external file as the notary declares it, and the invitation for that person to enter the file with
 * their own account (add-tramite-notarial-externo). The identity number is stored like the notary's
 * ({@link ProtectedIdNumber}): encrypted, with its keyed hash and the last 4 digits. Of the invitation link only the
 * SHA-256 of the token is kept; it expires and links one account, once.
 */
@Entity
@Table(name = "transfer_party_invite", schema = "notary")
public class TransferPartyInvite extends AuditableEntity {

    public static final String PENDING = "PENDING";
    public static final String EXPIRED = "EXPIRED";
    public static final String LINKED = "LINKED";

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "transfer_id", nullable = false, updatable = false)
    private UUID transferId;

    @Enumerated(EnumType.STRING)
    @Column(name = "party", nullable = false, updatable = false, length = 10)
    private TransferParty party;

    @Column(name = "full_name", nullable = false, length = 160)
    private String fullName;

    @Column(name = "id_type", nullable = false, length = 20)
    private String idType;

    @Column(name = "id_number_encrypted", nullable = false)
    private String idNumberEncrypted;

    @Column(name = "id_number_hash", nullable = false, length = 64)
    private String idNumberHash;

    @Column(name = "id_number_last4", nullable = false, length = 4)
    private String idNumberLast4;

    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "sends", nullable = false)
    private int sends;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    @Column(name = "linked_user_id")
    private UUID linkedUserId;

    @Column(name = "linked_at")
    private Instant linkedAt;

    @Column(name = "consent_version", length = 20)
    private String consentVersion;

    protected TransferPartyInvite() {
    }

    /** What the notary declares of a party; the number travels already protected. */
    public record Person(String fullName, String idType, ProtectedIdNumber idNumber, String email, String phone) {
    }

    public static TransferPartyInvite invite(UUID transferId, TransferParty party, Person person, String tokenHash,
                                             Instant now, Duration ttl) {
        TransferPartyInvite invite = new TransferPartyInvite();
        invite.id = UUID.randomUUID();
        invite.transferId = Objects.requireNonNull(transferId);
        invite.party = Objects.requireNonNull(party);
        invite.fullName = Objects.requireNonNull(person.fullName());
        invite.idType = Objects.requireNonNull(person.idType());
        invite.idNumberEncrypted = person.idNumber().encrypted();
        invite.idNumberHash = person.idNumber().hash();
        invite.idNumberLast4 = person.idNumber().last4();
        invite.email = Objects.requireNonNull(person.email());
        invite.phone = person.phone();
        invite.tokenHash = Objects.requireNonNull(tokenHash);
        invite.expiresAt = now.plus(ttl);
        invite.sends = 1;
        invite.lastSentAt = now;
        return invite;
    }

    /**
     * A new link replaces the former one (which stops working), optionally to a corrected e-mail or phone.
     *
     * @param maxSends how many links one invitation may get in all
     */
    public void resend(String newTokenHash, String newEmail, String newPhone, Instant now, Duration ttl, int maxSends) {
        if (isLinked()) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_INVITE_ALREADY_LINKED,
                    "This party already entered the file");
        }
        if (sends >= maxSends) {
            throw new QuotaExceededException(TransferErrorCodes.TRANSFER_INVITE_SEND_LIMIT,
                    "Too many invitations for this party");
        }
        this.tokenHash = Objects.requireNonNull(newTokenHash);
        if (newEmail != null) {
            this.email = newEmail;
        }
        if (newPhone != null) {
            this.phone = newPhone;
        }
        this.expiresAt = now.plus(ttl);
        this.sends++;
        this.lastSentAt = now;
    }

    /** One use: the account that accepts stays linked, with the version of the consent text it accepted. */
    public void link(UUID userId, String acceptedConsentVersion, Instant now) {
        if (isLinked()) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_INVITE_USED, "The invitation was already used");
        }
        if (isExpired(now)) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_INVITE_EXPIRED, "The invitation expired");
        }
        this.linkedUserId = Objects.requireNonNull(userId);
        this.linkedAt = Objects.requireNonNull(now);
        this.consentVersion = Objects.requireNonNull(acceptedConsentVersion);
    }

    public boolean isLinked() {
        return linkedUserId != null;
    }

    public boolean isExpired(Instant now) {
        return !isLinked() && !now.isBefore(expiresAt);
    }

    public String state(Instant now) {
        return isLinked() ? LINKED : isExpired(now) ? EXPIRED : PENDING;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public TransferParty getParty() {
        return party;
    }

    public String getFullName() {
        return fullName;
    }

    public String getIdType() {
        return idType;
    }

    public String getIdNumberEncrypted() {
        return idNumberEncrypted;
    }

    public String getIdNumberHash() {
        return idNumberHash;
    }

    public String getIdNumberLast4() {
        return idNumberLast4;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public int getSends() {
        return sends;
    }

    public Instant getLastSentAt() {
        return lastSentAt;
    }

    public UUID getLinkedUserId() {
        return linkedUserId;
    }

    public Instant getLinkedAt() {
        return linkedAt;
    }

    public String getConsentVersion() {
        return consentVersion;
    }
}
