package ai.motoria.messaging.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One WhatsApp conversation per number (add-whatsapp-asistente, design D3). Holds who answers (assistant or operator),
 * the step of the assistant and the last message of the customer, which opens the 24-hour window. Transitions are
 * guarded here and repeated by CHECK constraints in V75; an invalid one throws {@link IllegalStateException}.
 */
@Entity(name = "MessagingConversation")
@Table(name = "conversation", schema = "messaging")
public class Conversation extends AuditableEntity {

    public static final int MAX_BOT_DATA = 1000;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "wa_id", nullable = false, length = 20, updatable = false)
    private String waId;

    @Column(name = "profile_name", length = 120)
    private String profileName;

    @Column(name = "user_id")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 10)
    private ConversationState state;

    @Column(name = "assigned_to", length = 255)
    private String assignedTo;

    @Column(name = "last_inbound_at")
    private Instant lastInboundAt;

    @Column(name = "last_outbound_at")
    private Instant lastOutboundAt;

    @Column(name = "bot_flow", length = 30)
    private String botFlow;

    @Column(name = "bot_data", length = MAX_BOT_DATA)
    private String botData;

    @Column(name = "unknown_count", nullable = false)
    private int unknownCount;

    @Column(name = "handoff_at")
    private Instant handoffAt;

    @Column(name = "handoff_reason", length = 200)
    private String handoffReason;

    @Column(name = "closed_at")
    private Instant closedAt;

    /** Last listing the person wrote about by its code (add-plan-maestro-comercial D2); null when none. */
    @Column(name = "listing_id")
    private UUID listingId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Conversation() {
    }

    public static Conversation open(String waId, String profileName, UUID userId) {
        Conversation conversation = new Conversation();
        conversation.id = UUID.randomUUID();
        conversation.waId = Objects.requireNonNull(waId);
        conversation.profileName = cut(profileName, 120);
        conversation.userId = userId;
        conversation.state = ConversationState.BOT;
        return conversation;
    }

    /** A message of the customer: opens the window and reopens a closed conversation with the assistant. */
    public void inbound(Instant at, String newProfileName) {
        if (lastInboundAt == null || at.isAfter(lastInboundAt)) {
            lastInboundAt = at;
        }
        if (newProfileName != null && !newProfileName.isBlank()) {
            profileName = cut(newProfileName.strip(), 120);
        }
        if (state == ConversationState.CLOSED) {
            state = ConversationState.BOT;
            closedAt = null;
            assignedTo = null;
            resetBot();
        }
    }

    public void outbound(Instant at) {
        lastOutboundAt = at;
    }

    public boolean windowOpen(Instant now) {
        return CustomerServiceWindow.isOpen(lastInboundAt, now);
    }

    /** The assistant hands the conversation to a person (asked by the customer or after not understanding twice). */
    public void handOff(String reason, Instant now) {
        if (state == ConversationState.HUMAN) {
            return;
        }
        state = ConversationState.HUMAN;
        handoffAt = now;
        handoffReason = cut(reason, 200);
        closedAt = null;
        resetBot();
    }

    /** An operator takes the conversation (from the assistant or from another operator). */
    public void takeOver(String operator, Instant now) {
        if (state == ConversationState.CLOSED) {
            throw new IllegalStateException("The conversation is closed");
        }
        if (state != ConversationState.HUMAN) {
            handOff("Tomada por un operador", now);
        }
        assignedTo = Objects.requireNonNull(operator);
    }

    public void returnToBot() {
        if (state != ConversationState.HUMAN) {
            throw new IllegalStateException("Only a conversation with an operator returns to the assistant");
        }
        state = ConversationState.BOT;
        assignedTo = null;
        resetBot();
    }

    public void close(Instant now) {
        if (state == ConversationState.CLOSED) {
            throw new IllegalStateException("The conversation is already closed");
        }
        state = ConversationState.CLOSED;
        closedAt = now;
        assignedTo = null;
        resetBot();
    }

    public void linkUser(UUID user) {
        if (userId == null) {
            userId = user;
        }
    }

    /** The person wrote about this listing (by its code): the operator and the assistant know which car it is. */
    public void aboutListing(UUID listing) {
        listingId = Objects.requireNonNull(listing);
    }

    public UUID getListingId() {
        return listingId;
    }

    public void botStep(String flow, String data) {
        botFlow = flow;
        botData = data == null ? null : cut(data, MAX_BOT_DATA);
    }

    public void understood() {
        unknownCount = 0;
    }

    /** @return how many messages in a row the assistant did not understand */
    public int notUnderstood() {
        return ++unknownCount;
    }

    private void resetBot() {
        botFlow = null;
        botData = null;
        unknownCount = 0;
    }

    private static String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }

    public UUID getId() {
        return id;
    }

    public String getWaId() {
        return waId;
    }

    public String getProfileName() {
        return profileName;
    }

    public UUID getUserId() {
        return userId;
    }

    public ConversationState getState() {
        return state;
    }

    public String getAssignedTo() {
        return assignedTo;
    }

    public Instant getLastInboundAt() {
        return lastInboundAt;
    }

    public Instant getLastOutboundAt() {
        return lastOutboundAt;
    }

    public String getBotFlow() {
        return botFlow;
    }

    public String getBotData() {
        return botData;
    }

    public int getUnknownCount() {
        return unknownCount;
    }

    public Instant getHandoffAt() {
        return handoffAt;
    }

    public String getHandoffReason() {
        return handoffReason;
    }

    public Instant getClosedAt() {
        return closedAt;
    }
}
