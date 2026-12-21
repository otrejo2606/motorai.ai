package ai.motoria.messaging.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** add-whatsapp-asistente D7: Spanish keyword rules, accents and case ignored, codes first. */
class RuleIntentClassifierTest {

    private final RuleIntentClassifier classifier = new RuleIntentClassifier();

    private Intent intent(String text) {
        return classifier.classify(text, true).intent();
    }

    @Test
    void recognizesTheMainIntents() {
        assertEquals(Intent.GREETING, intent("Hola, buenas tardes"));
        assertEquals(Intent.VERIFY, intent("Quiero verificar un carro"));
        assertEquals(Intent.STATUS, intent("¿Cuál es el estado de mi verificación?"));
        assertEquals(Intent.FAQ_PRICES, intent("¿Cuánto cuesta la verificación?"));
        assertEquals(Intent.FAQ_CHECKS, intent("¿Qué revisan?"));
        assertEquals(Intent.FAQ_WARRANTY, intent("Info de la GARANTÍA"));
        assertEquals(Intent.FAQ_SEAL, intent("el sello trust"));
        assertEquals(Intent.HUMAN, intent("Quiero hablar con una persona"));
        assertEquals(Intent.OPT_OUT, intent("BAJA"));
        assertEquals(Intent.OPT_IN, intent("Alta"));
        assertEquals(Intent.YES, intent("Sí"));
        assertEquals(Intent.NO, intent("no"));
        assertEquals(Intent.CANCEL, intent("Cancelar"));
        assertEquals(Intent.UNKNOWN, intent("asdf qwerty"));
    }

    @Test
    void menuNumbersOnlyOutsideAFlow() {
        assertEquals(Intent.VERIFY, classifier.classify("1", true).intent());
        assertEquals(Intent.HUMAN, classifier.classify("7", true).intent());
        assertEquals(Intent.UNKNOWN, classifier.classify("1", false).intent());
    }

    @Test
    void aTrackingCodeWinsAndIsUpperCased() {
        IntentClassifier.Classification claim = classifier.classify("mi caso es mot-a-7k3pq, ¿cómo va?", true);
        assertEquals(Intent.STATUS, claim.intent());
        assertEquals("MOT-A-7K3PQ", claim.code());
        assertEquals("VER-ABCDE", classifier.classify("VER-ABCDE", false).code());
        assertEquals("MOT-23456", classifier.classify("MOT-23456 hola", true).code());
        // Confusable characters (0, O, 1, I, L) are not part of a code.
        assertNull(classifier.classify("VER-0O1IL", true).code());
    }

    /** add-plan-maestro-comercial D1: «MOT-» with only digits is a listing; with a letter, a partner request. */
    @Test
    void aListingCodeIsRecognizedInThePrefilledMessage() {
        IntentClassifier.Classification listing = classifier.classify("Quiero verificar el Toyota RAV4 mot-2587", true);
        assertEquals("MOT-2587", listing.code());
        assertEquals("MOT-123456", classifier.classify("MOT-123456", true).code());
        assertEquals("MOT-2345A", classifier.classify("MOT-2345A", true).code());
        assertEquals(null, classifier.classify("MOT-12", true).code());
    }
}
