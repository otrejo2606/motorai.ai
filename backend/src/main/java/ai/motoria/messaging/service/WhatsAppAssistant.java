package ai.motoria.messaging.service;

import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.port.CoverageCaseLookupPort;
import ai.motoria.common.port.CoverageCaseLookupPort.CaseStatus;
import ai.motoria.common.port.ListingCodePort;
import ai.motoria.common.port.ListingCodePort.ListingRef;
import ai.motoria.common.port.VerificationOrderingPort;
import ai.motoria.common.port.VerificationOrderingPort.OrderStatus;
import ai.motoria.common.port.VerificationOrderingPort.PlacedOrder;
import ai.motoria.common.port.VerificationOrderingPort.Price;
import ai.motoria.messaging.domain.ConsentSource;
import ai.motoria.messaging.domain.Conversation;
import ai.motoria.messaging.domain.ConversationLink;
import ai.motoria.messaging.domain.LinkKind;
import ai.motoria.messaging.domain.WaIds;
import ai.motoria.messaging.repository.ConversationLinkRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Rule-based assistant of the WhatsApp channel (add-whatsapp-asistente, design D7). It answers only while the
 * conversation is with the assistant (state BOT) and always right after a message of the customer, so the 24-hour
 * window is open. It places verification orders through the same rules as the portal, reads statuses by code only for
 * the owner of the number, answers the frequent questions and hands the conversation to a person when asked or after
 * not understanding twice in a row.
 */
@ApplicationScoped
public class WhatsAppAssistant {

    static final String FLOW_STATUS = "STATUS_CODE";
    static final String FLOW_PLATE = "VERIFY_PLATE";
    static final String FLOW_LEVEL = "VERIFY_LEVEL";
    static final String FLOW_CONSENT = "VERIFY_CONSENT";
    static final String FLOW_NAME = "VERIFY_NAME";
    static final String FLOW_CONFIRM = "VERIFY_CONFIRM";
    static final String BASIC = "BASIC";
    static final String FULL = "FULL";

    @Inject
    IntentClassifier classifier;

    @Inject
    AssistantTexts texts;

    @Inject
    VerificationOrderingPort verifications;

    @Inject
    CoverageCaseLookupPort coverage;

    @Inject
    ListingCodePort listingCodes;

    @Inject
    ConversationLinkRepository links;

    @Inject
    ConsentService consents;

    @Inject
    HandoffNotifier handoffNotifier;

    @Inject
    WhatsAppSettings settings;

    /**
     * @param text text of the customer's message; null for media the assistant cannot read
     * @return replies to send, in order (empty when the assistant stays silent)
     */
    public List<String> reply(Conversation conversation, String text, Instant now) {
        if (text == null || text.isBlank()) {
            return List.of(texts.text("media.not.supported"));
        }
        String flow = conversation.getBotFlow();
        IntentClassifier.Classification classification = classifier.classify(text, flow == null);
        Intent intent = classification.intent();
        if (classification.code() != null) {
            conversation.botStep(null, null);
            if (ListingCodePort.isListingCode(classification.code())) {
                Optional<ListingRef> listing = listingCodes.findByCode(classification.code());
                if (listing.isPresent()) {
                    return aboutListing(conversation, listing.get());
                }
            }
            return status(conversation, classification.code());
        }
        switch (intent) {
            case CANCEL -> {
                conversation.botStep(null, null);
                conversation.understood();
                return flow == null ? List.of(texts.text("menu")) : List.of(texts.text("cancelled"), texts.text("menu"));
            }
            case OPT_OUT -> {
                conversation.understood();
                consents.record(conversation.getWaId(), conversation.getUserId(), false, ConsentSource.WHATSAPP,
                        "Respondió " + RuleIntentClassifier.normalize(text).toUpperCase(Locale.ROOT) + " por WhatsApp",
                        now);
                return List.of(texts.text("optout.done"));
            }
            case OPT_IN -> {
                conversation.understood();
                consents.record(conversation.getWaId(), conversation.getUserId(), true, ConsentSource.WHATSAPP,
                        "Respondió " + RuleIntentClassifier.normalize(text).toUpperCase(Locale.ROOT) + " por WhatsApp",
                        now);
                return List.of(texts.text("optin.done"));
            }
            case HUMAN -> {
                return handOff(conversation, "Pidió hablar con una persona", "handoff", now);
            }
            default -> {
                // handled below
            }
        }
        if (flow != null && intent == Intent.GREETING && !FLOW_NAME.equals(flow)) {
            // «Hola» or «menú» in the middle of a flow starts again.
            conversation.botStep(null, null);
            flow = null;
        }
        if (FLOW_STATUS.equals(flow) && intent != Intent.UNKNOWN && intent != Intent.YES && intent != Intent.NO) {
            conversation.botStep(null, null);
            flow = null;
        }
        if (flow != null) {
            return step(conversation, flow, intent, text, now);
        }
        return switch (intent) {
            case GREETING -> {
                conversation.understood();
                String name = conversation.getProfileName() == null ? "" : ", " + firstName(conversation.getProfileName());
                yield List.of(texts.text("greeting", name), texts.text("menu"));
            }
            case VERIFY -> startVerification(conversation, text);
            case STATUS -> {
                conversation.understood();
                conversation.botStep(FLOW_STATUS, null);
                yield List.of(texts.text("status.ask.code"));
            }
            case FAQ_PRICES -> {
                conversation.understood();
                yield List.of(texts.text("faq.prices", priceLines()));
            }
            case FAQ_CHECKS -> {
                conversation.understood();
                yield List.of(texts.text("faq.checks"));
            }
            case FAQ_WARRANTY -> {
                conversation.understood();
                yield List.of(texts.text("faq.warranty"));
            }
            case FAQ_SEAL -> {
                conversation.understood();
                yield List.of(texts.text("faq.seal", settings.portalBaseUrl()));
            }
            default -> notUnderstood(conversation, List.of(texts.text("not.understood"), texts.text("menu")), now);
        };
    }

    // ---------- Verification order ----------

    private List<String> startVerification(Conversation conversation, String text) {
        conversation.understood();
        if (offered(BASIC).isEmpty() && offered(FULL).isEmpty()) {
            conversation.botStep(null, null);
            return List.of(texts.text("verify.unavailable", settings.portalBaseUrl()));
        }
        String plate = Plates.prefilled(text);
        if (plate == null) {
            conversation.botStep(FLOW_PLATE, null);
            return List.of(texts.text("verify.ask.plate"));
        }
        // Prefilled message from the portal («Placa: BCD123», with the plan name).
        String normalized = RuleIntentClassifier.normalize(text);
        String level = normalized.contains("evaluacion completa") ? FULL
                : normalized.contains("expediente digital") ? BASIC : null;
        Map<String, String> data = BotData.read(null);
        data.put("plate", plate);
        if (level != null && offered(level).isPresent()) {
            data.put("level", level);
            return afterLevel(conversation, data);
        }
        conversation.botStep(FLOW_LEVEL, BotData.write(data));
        return List.of(texts.text("verify.ask.level", plate, levelLines()));
    }

    /**
     * «Pedir verificación» from a listing page (add-plan-maestro-comercial D2): the message carries the listing code, so
     * the conversation is tied to the listing and the levels are offered right away with the plate of the listing,
     * which the person never has to type. The plate is not repeated in the chat (only the name and the code).
     */
    private List<String> aboutListing(Conversation conversation, ListingRef listing) {
        conversation.understood();
        conversation.aboutListing(listing.id());
        link(conversation, LinkKind.LISTING, listing.id(), listing.code());
        if (!listing.published()) {
            return List.of(texts.text("listing.not.available", listing.code()), texts.text("menu"));
        }
        if (offered(BASIC).isEmpty() && offered(FULL).isEmpty()) {
            return List.of(texts.text("verify.unavailable", settings.portalBaseUrl()));
        }
        Map<String, String> data = BotData.read(null);
        data.put("listing", listing.code());
        data.put("label", label(listing));
        if (listing.plate() == null || !Plates.isValid(Plates.fromChat(listing.plate()))) {
            conversation.botStep(FLOW_PLATE, BotData.write(data));
            return List.of(texts.text("listing.verify.ask.plate", label(listing)));
        }
        data.put("plate", Plates.fromChat(listing.plate()));
        conversation.botStep(FLOW_LEVEL, BotData.write(data));
        return List.of(texts.text("listing.verify.offer", label(listing), levelLines()));
    }

    private static String label(ListingRef listing) {
        String name = listing.name() == null || listing.name().isBlank() ? "carro" : listing.name();
        return name.length() > 80 ? name.substring(0, 80) + " " + listing.code() : name + " " + listing.code();
    }

    /** Summary before placing the order: the plate, or the listing when the plate came from it. */
    private String confirmText(Map<String, String> data) {
        String level = texts.text("level." + data.get("level"));
        String price = money(offered(data.get("level")).orElse(null));
        if (data.get("label") != null && data.get("listing") != null) {
            return texts.text("verify.confirm.listing", data.get("label"), level, price, data.get("name"));
        }
        return texts.text("verify.confirm", data.get("plate"), level, price, data.get("name"));
    }

    private List<String> step(Conversation conversation, String flow, Intent intent, String text, Instant now) {
        Map<String, String> data = BotData.read(conversation.getBotData());
        switch (flow) {
            case FLOW_STATUS -> {
                return notUnderstood(conversation, List.of(texts.text("status.ask.code")), now);
            }
            case FLOW_PLATE -> {
                String plate = Plates.fromChat(text);
                if (!Plates.isValid(plate)) {
                    return notUnderstood(conversation, List.of(texts.text("verify.invalid.plate")), now);
                }
                conversation.understood();
                data.put("plate", plate);
                data.remove("label");
                conversation.botStep(FLOW_LEVEL, BotData.write(data));
                return List.of(texts.text("verify.ask.level", plate, levelLines()));
            }
            case FLOW_LEVEL -> {
                String level = level(text);
                if (level == null || offered(level).isEmpty()) {
                    return notUnderstood(conversation, List.of(texts.text("verify.invalid.level")), now);
                }
                conversation.understood();
                data.put("level", level);
                return afterLevel(conversation, data);
            }
            case FLOW_CONSENT -> {
                if (intent == Intent.YES) {
                    conversation.understood();
                    data.put("consent", "1");
                    conversation.botStep(FLOW_NAME, BotData.write(data));
                    return List.of(texts.text("verify.ask.name"));
                }
                if (intent == Intent.NO) {
                    conversation.understood();
                    data.remove("level");
                    conversation.botStep(FLOW_LEVEL, BotData.write(data));
                    return List.of(texts.text("verify.consent.no"));
                }
                return notUnderstood(conversation, List.of(texts.text("verify.ask.consent")), now);
            }
            case FLOW_NAME -> {
                String name = text.strip().replaceAll("\\s+", " ");
                if (name.length() < 2 || name.length() > 120 || name.chars().noneMatch(Character::isLetter)) {
                    return notUnderstood(conversation, List.of(texts.text("verify.invalid.name")), now);
                }
                conversation.understood();
                data.put("name", name);
                conversation.botStep(FLOW_CONFIRM, BotData.write(data));
                return List.of(confirmText(data));
            }
            case FLOW_CONFIRM -> {
                if (intent == Intent.YES) {
                    conversation.understood();
                    return place(conversation, data, now);
                }
                if (intent == Intent.NO) {
                    conversation.understood();
                    conversation.botStep(null, null);
                    return List.of(texts.text("cancelled"), texts.text("menu"));
                }
                return notUnderstood(conversation, List.of(confirmText(data)), now);
            }
            default -> {
                conversation.botStep(null, null);
                return reply(conversation, text, now);
            }
        }
    }

    private List<String> afterLevel(Conversation conversation, Map<String, String> data) {
        if (FULL.equals(data.get("level"))) {
            conversation.botStep(FLOW_CONSENT, BotData.write(data));
            return List.of(texts.text("verify.ask.consent"));
        }
        conversation.botStep(FLOW_NAME, BotData.write(data));
        return List.of(texts.text("verify.ask.name"));
    }

    private List<String> place(Conversation conversation, Map<String, String> data, Instant now) {
        // Without a linked account the order belongs to the conversation (the guest requester is its id).
        UUID requester = conversation.getUserId() != null ? conversation.getUserId() : conversation.getId();
        PlacedOrder order;
        try {
            order = verifications.place(requester, data.get("plate"), data.get("level"), data.get("name"),
                    "+" + conversation.getWaId(), "1".equals(data.get("consent")));
        } catch (MotoriaException exception) {
            conversation.botStep(null, null);
            Log.infov("whatsapp.assistant.order.refused conversation={0} code={1}", conversation.getId(),
                    exception.getCode());
            return List.of(switch (exception.getCode()) {
                case "VERIFICATION_TOO_MANY_OPEN" -> texts.text("verify.error.too.many", settings.portalBaseUrl());
                case "VERIFICATION_NOT_AVAILABLE", "VERIFICATION_PRICE_MISMATCH" ->
                        texts.text("verify.unavailable", settings.portalBaseUrl());
                default -> texts.text("verify.error.generic");
            });
        }
        conversation.botStep(null, null);
        link(conversation, LinkKind.VERIFICATION_ORDER, order.id(), order.code());
        String payment = order.checkoutUrl() != null ? order.checkoutUrl()
                : settings.portalBaseUrl() + "/mis-verificaciones";
        List<String> replies = new ArrayList<>();
        replies.add(texts.text("verify.created", order.code(), money(new Price(order.amount(), order.currency())),
                payment));
        if (!consents.optedIn(conversation.getWaId())) {
            replies.add(texts.text("verify.optin"));
        }
        Log.infov("whatsapp.assistant.order.placed conversation={0} order={1}", conversation.getId(), order.id());
        return replies;
    }

    // ---------- Status by code ----------

    private List<String> status(Conversation conversation, String code) {
        if (code.startsWith("VER-")) {
            Optional<OrderStatus> found = verifications.findByCode(code).filter(order -> owns(conversation, order));
            if (found.isEmpty()) {
                return notFound(conversation, code);
            }
            conversation.understood();
            OrderStatus order = found.get();
            link(conversation, LinkKind.VERIFICATION_ORDER, order.id(), order.code());
            List<String> replies = new ArrayList<>();
            replies.add(texts.text("status.verification", order.code(), order.plate(),
                    texts.text("verification.status." + order.status())));
            if ("PENDING_PAYMENT".equals(order.status()) && order.checkoutUrl() != null) {
                replies.add(texts.text("status.verification.pay", order.checkoutUrl()));
            } else if ("DELIVERED".equals(order.status())) {
                replies.add(texts.text("status.verification.report", settings.portalBaseUrl()));
            }
            return replies;
        }
        Optional<CaseStatus> found = coverage.findByCode(code).filter(item -> owns(conversation, item.ownerId()));
        if (found.isEmpty()) {
            return notFound(conversation, code);
        }
        conversation.understood();
        CaseStatus item = found.get();
        if (item.kind() == CoverageCaseLookupPort.CaseKind.CLAIM) {
            link(conversation, LinkKind.CLAIM, item.id(), item.code());
            return List.of(texts.text("status.claim", item.code(), item.statusText()));
        }
        link(conversation, LinkKind.PARTNER_REQUEST, item.id(), item.code());
        return List.of(texts.text("status.request", item.product(), item.code(), item.statusText()));
    }

    /** The order of this number: placed from it, with its phone as contact, or of the linked account. */
    static boolean owns(Conversation conversation, OrderStatus order) {
        return owns(conversation, order.requesterId()) || WaIds.samePhone(conversation.getWaId(), order.contactPhone());
    }

    static boolean owns(Conversation conversation, UUID ownerId) {
        return ownerId != null && (ownerId.equals(conversation.getId()) || ownerId.equals(conversation.getUserId()));
    }

    /** Unknown and not-owned codes answer the same, and count as not understood (no guessing of codes). */
    private List<String> notFound(Conversation conversation, String code) {
        return notUnderstood(conversation, List.of(texts.text("status.not.found", code)), Instant.now());
    }

    // ---------- Helpers ----------

    private List<String> notUnderstood(Conversation conversation, List<String> replies, Instant now) {
        int count = conversation.notUnderstood();
        if (count >= settings.handoffAfterUnknown()) {
            return handOff(conversation, "No entendió " + count + " mensajes seguidos", "handoff.unknown", now);
        }
        return replies;
    }

    private List<String> handOff(Conversation conversation, String reason, String textKey, Instant now) {
        conversation.handOff(reason, now);
        handoffNotifier.handedOff(conversation, reason);
        return List.of(texts.text(textKey));
    }

    private void link(Conversation conversation, LinkKind kind, UUID refId, String code) {
        if (!links.exists(conversation.getId(), kind, refId)) {
            links.persist(ConversationLink.of(conversation.getId(), kind, refId, code));
        }
    }

    private Optional<Price> offered(String level) {
        return level == null ? Optional.empty() : verifications.price(level);
    }

    private String levelLines() {
        return line(BASIC, "verify.level.basic") + "\n" + line(FULL, "verify.level.full");
    }

    private String priceLines() {
        return line(BASIC, "verify.level.basic").substring(3) + "\n" + line(FULL, "verify.level.full").substring(3);
    }

    private String line(String level, String key) {
        Optional<Price> price = offered(level);
        return price.isPresent() ? texts.text(key, money(price.get()))
                : (BASIC.equals(level) ? "1. " : "2. ") + texts.text("verify.level.off", texts.text("level." + level));
    }

    static String level(String text) {
        String n = RuleIntentClassifier.normalize(text);
        if (n.equals("1") || n.contains("basic") || n.contains("digital") || n.contains("expediente")) {
            return BASIC;
        }
        if (n.equals("2") || n.contains("complet") || n.contains("full") || n.contains("presencial")
                || n.contains("taller")) {
            return FULL;
        }
        return null;
    }

    static String money(Price price) {
        if (price == null || price.amount() == null) {
            return "-";
        }
        DecimalFormat format = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));
        String amount = format.format(price.amount().setScale(2, RoundingMode.HALF_UP));
        return switch (price.currency()) {
            case "USD" -> "US$" + amount;
            case "CRC" -> "₡" + amount;
            default -> price.currency() + " " + amount;
        };
    }

    private static String firstName(String name) {
        String first = name.strip().split("\\s+")[0];
        return first.length() > 30 ? first.substring(0, 30) : first;
    }
}
