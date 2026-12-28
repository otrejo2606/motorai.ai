package ai.motoria.listing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.ListingQuestion;
import ai.motoria.listing.dto.ListingQuestionViews;
import ai.motoria.listing.exception.ListingNotFoundException;
import ai.motoria.listing.repository.ListingQuestionRepository;
import ai.motoria.listing.repository.ListingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Public questions: who asks and answers, the daily limit, the moderation and the notifications. */
class ListingQuestionServiceTest {

    private final ListingQuestionRepository questions = mock(ListingQuestionRepository.class);
    private final ListingRepository listings = mock(ListingRepository.class);
    private final NotificationPort notifications = mock(NotificationPort.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID buyer = UUID.randomUUID();
    private ListingQuestionService service;
    private Listing listing;

    @BeforeEach
    void setUp() {
        service = new ListingQuestionService();
        service.questions = questions;
        service.listings = listings;
        service.notificationPort = notifications;
        service.currentUser = currentUser;
        listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Title",
                "Description", BigDecimal.valueOf(10_000_000), "CRC", 50_000);
        listing.submitForReview();
        listing.publish();
        when(listings.findByIdOptional(listing.getId())).thenReturn(Optional.of(listing));
        when(currentUser.id()).thenReturn(buyer);
        when(currentUser.optionalId()).thenReturn(Optional.of(buyer));
    }

    @Test
    void aPublishedQuestionIsToldToTheSeller() {
        ListingQuestionViews.Question view = service.ask(listing.getId(), "¿Tiene RTV al día?");

        assertEquals("PUBLISHED", view.status());
        assertTrue(view.mine());
        verify(questions).persist(any(ListingQuestion.class));
        verify(notifications).notify(eq(listing.getSellerId()), eq(NotificationType.LISTING_QUESTION), anyString(),
                anyString(), eq("/listings/" + listing.getId() + "#preguntas"));
    }

    @Test
    void aHeldQuestionIsNotToldToTheSellerYet() {
        ListingQuestionViews.Question view = service.ask(listing.getId(), "Escríbame al 8888-0000");

        assertEquals("HELD", view.status());
        assertTrue(view.holdReasons().contains("PHONE"));
        verify(notifications, never()).notify(any(), any(), anyString(), anyString(), anyString());
    }

    @Test
    void theSellerCannotAskOnTheirOwnListing() {
        when(currentUser.id()).thenReturn(listing.getSellerId());
        assertThrows(BusinessRuleException.class, () -> service.ask(listing.getId(), "¿Hola?"));
    }

    @Test
    void aClosedListingOnlyTakesQuestionsFromVerifiedBuyers() {
        service.contactGates = mock(ai.motoria.common.port.ListingContactGates.class);
        org.mockito.Mockito.doThrow(new ForbiddenOperationException("HIGH_END_VERIFIED_BUYERS_ONLY", "verify"))
                .when(service.contactGates).requireBuyerAllowed(listing.getId(), buyer);

        assertThrows(ForbiddenOperationException.class, () -> service.ask(listing.getId(), "¿Precio final?"));
        verify(questions, never()).persist(any(ListingQuestion.class));
    }

    @Test
    void thereIsADailyLimit() {
        when(questions.countAskedSince(eq(buyer), any(Instant.class))).thenReturn(10L);
        assertThrows(QuotaExceededException.class, () -> service.ask(listing.getId(), "¿Precio final?"));
    }

    @Test
    void onlyTheSellerAnswersAndTheAskerIsTold() {
        ListingQuestion question = ListingQuestion.ask(listing.getId(), listing.getSellerId(), buyer, "¿Precio final?",
                Instant.now());
        when(questions.findByIdOptional(question.getId())).thenReturn(Optional.of(question));

        assertThrows(ForbiddenOperationException.class,
                () -> service.answer(listing.getId(), question.getId(), "Negociable"));

        when(currentUser.id()).thenReturn(listing.getSellerId());
        service.answer(listing.getId(), question.getId(), "Negociable");
        verify(notifications).notify(eq(buyer), eq(NotificationType.LISTING_QUESTION), anyString(), anyString(),
                anyString());
    }

    @Test
    void othersNeverSeeTheStateNorAHeldAnswer() {
        ListingQuestion question = ListingQuestion.ask(listing.getId(), listing.getSellerId(), UUID.randomUUID(),
                "¿Precio final?", Instant.now());
        question.answer("Hablemos por WhatsApp", Instant.now());

        ListingQuestionViews.Question publicView = ListingQuestionService.view(question, buyer, false);
        assertNull(publicView.status());
        assertNull(publicView.answer());

        ListingQuestionViews.Question sellerView = ListingQuestionService.view(question, listing.getSellerId(), true);
        assertEquals("Hablemos por WhatsApp", sellerView.answer());
        assertTrue(sellerView.answerHeld());
        assertTrue(sellerView.canHide());
    }

    /** B8: the questions of a listing that is not published do not exist for the public. */
    @Test
    void theQuestionsOfAnUnpublishedListingAreNotPublic() {
        Listing draft = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Title",
                "Description", BigDecimal.valueOf(10_000_000), "CRC", 50_000);
        when(listings.findByIdOptional(draft.getId())).thenReturn(Optional.of(draft));

        assertThrows(ListingNotFoundException.class, () -> service.list(draft.getId(), 0, 10));
        verify(questions, never()).published(any());
    }

    /** B8: one report per user and question; repeating it does not inflate the count. */
    @Test
    void aUserReportsAQuestionOnce() {
        ListingQuestion question = ListingQuestion.ask(listing.getId(), listing.getSellerId(), UUID.randomUUID(),
                "¿Tiene el historial de mantenimiento?", Instant.now());
        when(questions.findByIdOptional(question.getId())).thenReturn(Optional.of(question));
        when(questions.recordReport(eq(question.getId()), eq(buyer), any())).thenReturn(true, false);

        service.report(listing.getId(), question.getId(), "Spam");
        service.report(listing.getId(), question.getId(), "Spam");

        assertEquals(1, question.getReportCount());
    }
}
