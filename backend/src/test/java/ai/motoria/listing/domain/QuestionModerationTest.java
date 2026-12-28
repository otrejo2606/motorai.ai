package ai.motoria.listing.domain;

import ai.motoria.listing.domain.QuestionModeration.Reason;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Public questions: the automatic moderation and the life of a question. */
class QuestionModerationTest {

    private static final Instant NOW = Instant.parse("2026-12-22T15:00:00Z");

    @Test
    void ordinaryQuestionsPass() {
        assertEquals(List.of(), QuestionModeration.check("¿Tiene las llaves de repuesto y el último marchamo al día?"));
        assertEquals(List.of(), QuestionModeration.check("¿Acepta ₡12 500 000 si cierro esta semana?"));
        assertEquals(List.of(), QuestionModeration.check("¿Cuántos km tiene? ¿Es 2019 o 2020?"));
        assertEquals(List.of(), QuestionModeration.check("¿Se puede ver el sábado en San José?"));
    }

    @Test
    void phonesAreHeld() {
        assertEquals(List.of(Reason.PHONE), QuestionModeration.check("Al 8888-0000 después de las 5"));
        assertEquals(List.of(Reason.PHONE), QuestionModeration.check("+506 7123 4567 por favor"));
        assertEquals(List.of(Reason.PHONE, Reason.OFF_PLATFORM),
                QuestionModeration.check("mi número es 8 8 8 8 0 0 0 0"));
    }

    @Test
    void fullWidthDigitsAndInvisibleCharactersDoNotHideAPhone() {
        assertEquals(List.of(Reason.PHONE), QuestionModeration.check("Al ８８８８-００００ después de las 5"));
        assertEquals(List.of(Reason.PHONE), QuestionModeration.check("Al 8888\u200B-\u200B0000 hoy"));
        assertEquals(List.of(Reason.PHONE), QuestionModeration.check("Al 8\u200B8\u200B8\u200B8\u200B0000 hoy"));
        assertEquals(List.of(Reason.PHONE), QuestionModeration.check("Al ٨٨٨٨-٠٠٠٠ hoy"), "Arabic-Indic digits");
        assertTrue(QuestionModeration.check("¿Me pasa su what\u200Bsapp?").contains(Reason.OFF_PLATFORM));
        assertTrue(QuestionModeration.check("ana.mora＠correo．cr").contains(Reason.EMAIL));
        assertTrue(QuestionModeration.check("ｗｗｗ.fotos.com").contains(Reason.LINK));
        assertEquals(List.of(), QuestionModeration.check("¿Acepta ₡１２ ５００ ０００?"), "a price is still a price");
    }

    @Test
    void emailsLinksAndOtherAppsAreHeld() {
        assertTrue(QuestionModeration.check("Escríbame a ana.mora@correo.cr").contains(Reason.EMAIL));
        assertEquals(List.of(Reason.EMAIL), QuestionModeration.check("ana arroba correo punto com"));
        assertEquals(List.of(Reason.LINK), QuestionModeration.check("Vea https://ejemplo.com/carro"));
        assertEquals(List.of(Reason.LINK), QuestionModeration.check("más fotos en fotoscarro.net"));
        assertEquals(List.of(Reason.OFF_PLATFORM), QuestionModeration.check("¿Me pasa su WhatsApp?"));
    }

    @Test
    void commonScamPhrasesAreHeld() {
        assertTrue(QuestionModeration.check("Le pago por Western Union").contains(Reason.SCAM));
        assertTrue(QuestionModeration.check("Pásame el código de verificación que le llegó").contains(Reason.SCAM));
        assertTrue(QuestionModeration.check("Necesito un depósito de garantía para apartarlo").contains(Reason.SCAM));
    }

    @Test
    void aHeldQuestionIsNotPublicUntilTheBackofficeApprovesIt() {
        ListingQuestion question = ListingQuestion.ask(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Escríbame al 8888-0000", NOW);
        assertEquals(ListingQuestion.Status.HELD, question.getStatus());
        assertFalse(question.isPublic());
        assertTrue(question.needsReview());
        assertTrue(question.holdReasons().contains("PHONE"));

        question.approve("backoffice@motoria.demo", NOW);
        assertTrue(question.isPublic());
        assertFalse(question.needsReview());
    }

    @Test
    void theSellerAnswersOnceHidesAndShows() {
        ListingQuestion question = ListingQuestion.ask(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "  ¿Tiene   RTV al día?  ", NOW);
        assertEquals("¿Tiene RTV al día?", question.getQuestion());
        question.answer("Sí, vence en agosto.", NOW);
        assertTrue(question.hasPublicAnswer());
        assertThrows(IllegalStateException.class, () -> question.answer("Otra", NOW));

        question.hideBySeller(NOW);
        assertEquals(ListingQuestion.Status.HIDDEN, question.getStatus());
        question.showBySeller(NOW);
        assertEquals(ListingQuestion.Status.PUBLISHED, question.getStatus());
    }

    @Test
    void aHeldAnswerWaitsAndCanBeRemovedSoTheSellerAnswersAgain() {
        ListingQuestion question = ListingQuestion.ask(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "¿Precio final?", NOW);
        question.answer("Hablemos por WhatsApp", NOW);
        assertFalse(question.hasPublicAnswer());
        assertTrue(question.needsReview());
        question.removeAnswer("backoffice@motoria.demo", NOW);
        question.answer("₡9 500 000, negociable.", NOW);
        assertTrue(question.hasPublicAnswer());
    }

    @Test
    void aReportedQuestionGoesToTheQueueAndStaysVisible() {
        ListingQuestion question = ListingQuestion.ask(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "¿Está chocado?", NOW);
        question.report("Ofensiva", NOW);
        assertTrue(question.isPublic());
        assertTrue(question.needsReview());
        assertEquals(1, question.getReportCount());
        question.remove("backoffice@motoria.demo", NOW);
        assertFalse(question.isPublic());
        assertFalse(question.needsReview());
    }
}
