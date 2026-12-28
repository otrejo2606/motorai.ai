package ai.motoria.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validation of the language model's explanation (add-comparador-precio, design D7): it may only word what the rules
 * delivered; anything else is discarded and the fixed texts are used.
 */
class RecommendationExplanationValidatorTest {

    private final RecommendationExplanationValidator validator = new RecommendationExplanationValidator(new ObjectMapper());

    private final List<RecommendationExplanationValidator.ItemFacts> items = List.of(
            new RecommendationExplanationValidator.ItemFacts("L1", "Toyota", "RAV4", Set.of("1", "2021", "45000",
                    "15500000")),
            new RecommendationExplanationValidator.ItemFacts("L2", "Kia", "Sportage", Set.of("2", "2019", "80000",
                    "12000000")));

    private RecommendationExplanationValidator.Result validate(String json) {
        return validator.validate(json, items, Set.of("20000000", "2"));
    }

    @Test
    void shouldAcceptTextsThatOnlyWordTheDeliveredData() {
        RecommendationExplanationValidator.Result result = validate("""
                {"summary": "Estas 2 opciones encajan con su presupuesto de 20.000.000.",
                 "items": [
                   {"ref": "L1", "text": "El Toyota RAV4 2021 tiene 45 000 km y su precio de 15.500.000 queda bajo el rango justo."},
                   {"ref": "L2", "text": "El Kia Sportage 2019 cuesta 12.000.000 pero tiene 80000 km."}
                 ]}
                """);

        assertTrue(result.valid(), "failure: " + result.failure());
        assertEquals(2, result.explanation().texts().size());
        assertTrue(result.explanation().texts().get(0).startsWith("El Toyota RAV4"));
    }

    @Test
    void shouldRejectAnswersThatAreNotTheContract() {
        assertEquals("EMPTY", validate(" ").failure());
        assertEquals("NOT_JSON", validate("Le recomiendo el Toyota").failure());
        assertEquals("NOT_OBJECT", validate("[1, 2]").failure());
        assertEquals("SCHEMA", validate("""
                {"items": []}
                """).failure());
        assertEquals("ITEM_COUNT", validate("""
                {"summary": "Opciones", "items": []}
                """).failure());
    }

    @Test
    void shouldRejectAChangedOrder() {
        RecommendationExplanationValidator.Result result = validate("""
                {"summary": "Opciones", "items": [
                  {"ref": "L2", "text": "Buen precio."}, {"ref": "L1", "text": "Pocos km."}]}
                """);

        assertFalse(result.valid());
        assertEquals("ORDER_CHANGED", result.failure());
    }

    @Test
    void shouldRejectNumbersThatWereNotDelivered() {
        RecommendationExplanationValidator.Result result = validate("""
                {"summary": "Opciones", "items": [
                  {"ref": "L1", "text": "Ahorra 3.000.000 frente al mercado."}, {"ref": "L2", "text": "Buen precio."}]}
                """);

        assertEquals("ITEM_NEW_NUMBER", result.failure());
    }

    @Test
    void shouldRejectSponsorshipWordsLinksAndOtherListings() {
        assertEquals("ITEM_FORBIDDEN_WORD", validate("""
                {"summary": "Opciones", "items": [
                  {"ref": "L1", "text": "Anuncio destacado."}, {"ref": "L2", "text": "Buen precio."}]}
                """).failure());
        assertEquals("SUMMARY_FORBIDDEN_WORD", validate("""
                {"summary": "Vea www.ejemplo.com", "items": [
                  {"ref": "L1", "text": "Pocos km."}, {"ref": "L2", "text": "Buen precio."}]}
                """).failure());
        assertEquals("ITEM_OTHER_LISTING", validate("""
                {"summary": "Opciones", "items": [
                  {"ref": "L1", "text": "Mejor que el Kia Sportage."}, {"ref": "L2", "text": "Buen precio."}]}
                """).failure());
        assertEquals("ITEM_UNKNOWN_REF", validate("""
                {"summary": "Opciones", "items": [
                  {"ref": "L1", "text": "Mejor que L2."}, {"ref": "L2", "text": "Buen precio."}]}
                """).failure());
    }

    @Test
    void numbersShouldIgnoreThousandSeparatorsAndModelNames() {
        assertEquals(List.of("4500000"), RecommendationExplanationValidator.numbers("Cuesta 4.500.000 colones"));
        assertEquals(List.of("4500000"), RecommendationExplanationValidator.numbers("Cuesta 4 500 000"));
        assertTrue(RecommendationExplanationValidator.numbers("Un RAV4 o un CX5").isEmpty());
    }
}
