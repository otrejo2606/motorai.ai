package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.common.port.ListingContactGates;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingQuestion;
import ai.motoria.listing.dto.ListingQuestionViews;
import ai.motoria.listing.exception.ListingNotFoundException;
import ai.motoria.listing.exception.ListingQuestionErrorCodes;
import ai.motoria.listing.repository.ListingQuestionRepository;
import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Public questions of a listing (idea taken from large marketplaces): anyone signed in asks, the seller answers, and
 * both stay visible to everyone. The automatic moderation holds phones, e-mails, links, invitations to other apps and
 * common scam phrases for the backoffice; the seller is told of each new question and the asker of the answer. At most
 * {@code motoria.listing.questions.daily-limit} questions per person and day.
 */
@ApplicationScoped
public class ListingQuestionService {

    static final String LINK = "/listings/%s#preguntas";

    @Inject
    ListingQuestionRepository questions;

    @Inject
    ListingRepository listings;

    @Inject
    NotificationPort notificationPort;

    @Inject
    CurrentUser currentUser;

    /** add-gama-alta-coleccion: «Solo compradores verificados». */
    @Inject
    ListingContactGates contactGates;

    /** Null in unit tests: the notice is then sent at once. */
    @Inject
    TransactionSynchronizationRegistry transactions;

    @ConfigProperty(name = "motoria.listing.questions.daily-limit", defaultValue = "10")
    int dailyLimit = 10;

    // ---------- public ----------

    @Transactional
    public ListingQuestionViews.Page list(UUID listingId, int page, int size) {
        Listing listing = listings.findByIdOptional(listingId).orElseThrow(() -> new ListingNotFoundException(listingId));
        Optional<UUID> caller = currentUser.optionalId();
        boolean seller = caller.map(listing.getSellerId()::equals).orElse(false);
        if (listing.getStatus() != ListingStatus.PUBLISHED && !seller && !currentUser.isBackoffice()) {
            // Same as the listing itself: an unpublished listing does not exist for the public.
            throw new ListingNotFoundException(listingId);
        }
        PanacheQuery<ListingQuestion> query = seller ? questions.forSeller(listingId) : questions.published(listingId);
        List<ListingQuestion> rows = new ArrayList<>();
        if (!seller && page <= 0 && caller.isPresent()) {
            // The asker sees their own held questions first, marked «in review».
            rows.addAll(questions.heldOf(listingId, caller.get()));
        }
        rows.addAll(query.page(ListingQuestionRepository.page(page, size)).list());
        List<ListingQuestionViews.Question> items = rows.stream()
                .map(question -> view(question, caller.orElse(null), seller)).toList();
        return new ListingQuestionViews.Page(items, Math.max(page, 0), Math.min(Math.max(size, 1), 50), query.count(),
                dailyLimit);
    }

    @Transactional
    public ListingQuestionViews.Question ask(UUID listingId, String text) {
        UUID askerId = currentUser.id();
        Listing listing = listings.findByIdOptional(listingId).orElseThrow(() -> new ListingNotFoundException(listingId));
        if (listing.getStatus() != ListingStatus.PUBLISHED) {
            throw new BusinessRuleException(ListingQuestionErrorCodes.QUESTION_LISTING_NOT_PUBLISHED,
                    "Only a published listing takes questions");
        }
        if (listing.getSellerId().equals(askerId)) {
            throw new BusinessRuleException(ListingQuestionErrorCodes.QUESTION_OWN_LISTING,
                    "The seller cannot ask on their own listing");
        }
        if (contactGates != null) {
            contactGates.requireBuyerAllowed(listingId, askerId);
        }
        Instant now = Instant.now();
        if (questions.countAskedSince(askerId, now.minus(Duration.ofDays(1))) >= dailyLimit) {
            throw new QuotaExceededException(ListingQuestionErrorCodes.QUESTION_DAILY_LIMIT,
                    "At most " + dailyLimit + " questions a day");
        }
        ListingQuestion question = ListingQuestion.ask(listingId, listing.getSellerId(), askerId, text, now);
        questions.persist(question);
        if (question.isPublic()) {
            notifySeller(listing, question);
        } else {
            Log.infov("listing.question.held question={0} listing={1} reasons={2}", question.getId(), listingId,
                    question.holdReasons());
        }
        return view(question, askerId, false);
    }

    @Transactional
    public ListingQuestionViews.Question answer(UUID listingId, UUID questionId, String text) {
        ListingQuestion question = ownQuestion(listingId, questionId);
        try {
            question.answer(text, Instant.now());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(ListingQuestionErrorCodes.QUESTION_ALREADY_ANSWERED, exception.getMessage());
        }
        if (question.hasPublicAnswer()) {
            notifyAsker(question);
        } else {
            Log.infov("listing.question.answer_held question={0} reasons={1}", question.getId(),
                    question.answerHoldReasons());
        }
        return view(question, question.getSellerId(), true);
    }

    @Transactional
    public ListingQuestionViews.Question hide(UUID listingId, UUID questionId, boolean hidden) {
        ListingQuestion question = ownQuestion(listingId, questionId);
        if (hidden) {
            question.hideBySeller(Instant.now());
        } else {
            question.showBySeller(Instant.now());
        }
        return view(question, question.getSellerId(), true);
    }

    @Transactional
    public void report(UUID listingId, UUID questionId, String reason) {
        UUID reporterId = currentUser.id();
        ListingQuestion question = find(questionId);
        if (!question.getListingId().equals(listingId) || !question.isPublic()) {
            throw new NotFoundException(ListingQuestionErrorCodes.QUESTION_NOT_FOUND, "Question not found");
        }
        Instant now = Instant.now();
        if (!questions.recordReport(questionId, reporterId, now)) {
            // One report per user and question: repeating it changes nothing (and says nothing).
            return;
        }
        question.report(reason, now);
        Log.infov("listing.question.reported question={0} count={1}", questionId, question.getReportCount());
    }

    // ---------- backoffice ----------

    @Transactional
    public PageResponse<ListingQuestionViews.ReviewItem> toReview(int page, int size) {
        PanacheQuery<ListingQuestion> query = questions.toReview();
        List<ListingQuestion> rows = query.page(ListingQuestionRepository.page(page, size)).list();
        Map<UUID, Listing> byId = listings.findByIds(rows.stream().map(ListingQuestion::getListingId).distinct().toList())
                .stream().collect(Collectors.toMap(Listing::getId, Function.identity()));
        List<ListingQuestionViews.ReviewItem> items = rows.stream().map(question -> {
            Listing listing = byId.get(question.getListingId());
            return new ListingQuestionViews.ReviewItem(question.getId(), question.getListingId(),
                    listing == null ? null : listing.displayName(), question.getQuestion(), question.getStatus().name(),
                    question.holdReasons(), question.getAnswer(), question.isAnswerHeld(),
                    question.answerHoldReasons(), question.getReportCount(), question.getLastReportReason(),
                    question.getReportedAt(), question.getCreatedAt(), question.getAnsweredAt());
        }).toList();
        return new PageResponse<>(items, Math.max(page, 0), Math.min(Math.max(size, 1), 50), query.count());
    }

    /** Publishes what was held and clears the reports; the seller or the asker is told what became public. */
    @Transactional
    public void approve(UUID questionId) {
        ListingQuestion question = find(questionId);
        boolean questionWasHeld = question.getStatus() == ListingQuestion.Status.HELD;
        boolean answerWasHeld = question.isAnswerHeld();
        question.approve(reviewer(), Instant.now());
        if (questionWasHeld && question.isPublic()) {
            listings.findByIdOptional(question.getListingId()).ifPresent(listing -> notifySeller(listing, question));
        }
        if (answerWasHeld && question.hasPublicAnswer()) {
            notifyAsker(question);
        }
    }

    @Transactional
    public void remove(UUID questionId, boolean answerOnly) {
        ListingQuestion question = find(questionId);
        if (answerOnly) {
            question.removeAnswer(reviewer(), Instant.now());
        } else {
            question.remove(reviewer(), Instant.now());
        }
    }

    // ---------- internals ----------

    private ListingQuestion ownQuestion(UUID listingId, UUID questionId) {
        ListingQuestion question = find(questionId);
        if (!question.getListingId().equals(listingId)) {
            throw new NotFoundException(ListingQuestionErrorCodes.QUESTION_NOT_FOUND, "Question not found");
        }
        if (!question.getSellerId().equals(currentUser.id())) {
            throw new ForbiddenOperationException(ListingQuestionErrorCodes.QUESTION_NOT_SELLER,
                    "Only the seller of the listing can do this");
        }
        return question;
    }

    private ListingQuestion find(UUID questionId) {
        return questions.findByIdOptional(questionId)
                .orElseThrow(() -> new NotFoundException(ListingQuestionErrorCodes.QUESTION_NOT_FOUND,
                        "Question not found"));
    }

    private String reviewer() {
        return currentUser.email().orElse(String.valueOf(currentUser.id()));
    }

    /**
     * The notice goes out once the question is saved, in its own transaction: a failing notice (a mail server down, a
     * notification type not yet allowed by the database) never loses the question or the answer.
     */
    private void afterCommit(Runnable notice) {
        Runnable safe = () -> {
            try {
                notice.run();
            } catch (RuntimeException exception) {
                Log.warnv(exception, "listing.question.notify_failed");
            }
        };
        if (transactions == null || transactions.getTransactionKey() == null) {
            safe.run();
            return;
        }
        Runnable inNewTransaction = () -> QuarkusTransaction.requiringNew().run(safe);
        transactions.registerInterposedSynchronization(new Synchronization() {
            @Override
            public void beforeCompletion() {
            }

            @Override
            public void afterCompletion(int status) {
                if (status == Status.STATUS_COMMITTED) {
                    try {
                        inNewTransaction.run();
                    } catch (RuntimeException exception) {
                        Log.warnv(exception, "listing.question.notify_failed");
                    }
                }
            }
        });
    }

    private void notifySeller(Listing listing, ListingQuestion question) {
        UUID sellerId = listing.getSellerId();
        String title = cut("Nueva pregunta sobre su anuncio: " + listing.displayName(), 160);
        String body = cut("«" + question.getQuestion() + "». Respóndala en la ficha del anuncio: la pregunta y su"
                + " respuesta quedan visibles para todos.", 600);
        String link = LINK.formatted(listing.getId());
        afterCommit(() -> notificationPort.notify(sellerId, NotificationType.LISTING_QUESTION, title, body, link));
    }

    private void notifyAsker(ListingQuestion question) {
        String name = listings.findByIdOptional(question.getListingId()).map(Listing::displayName).orElse("el anuncio");
        UUID askerId = question.getAskerId();
        String title = cut("El vendedor respondió su pregunta: " + name, 160);
        String body = cut("«" + question.getAnswer() + "»", 600);
        String link = LINK.formatted(question.getListingId());
        afterCommit(() -> notificationPort.notify(askerId, NotificationType.LISTING_QUESTION, title, body, link));
    }

    static ListingQuestionViews.Question view(ListingQuestion question, UUID caller, boolean seller) {
        boolean mine = caller != null && caller.equals(question.getAskerId());
        boolean showState = seller || mine;
        boolean showAnswer = question.hasPublicAnswer() || seller;
        return new ListingQuestionViews.Question(question.getId(), question.getQuestion(), question.getCreatedAt(),
                showAnswer ? question.getAnswer() : null, showAnswer ? question.getAnsweredAt() : null,
                showState ? question.getStatus().name() : null,
                showState ? question.holdReasons() : List.of(),
                seller && question.isAnswerHeld(),
                seller ? question.answerHoldReasons() : List.of(),
                mine, seller && question.getAnswer() == null && question.getStatus() != ListingQuestion.Status.REMOVED,
                seller);
    }

    private static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max - 3) + "..." : text;
    }
}
