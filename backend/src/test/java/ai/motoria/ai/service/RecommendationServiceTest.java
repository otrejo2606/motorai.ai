package ai.motoria.ai.service;

import ai.motoria.ai.domain.BuyerUsage;
import ai.motoria.ai.domain.ConfidenceLevel;
import ai.motoria.ai.domain.PricePosition;
import ai.motoria.ai.dto.PricingRequests;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.exception.LlmUnavailableException;
import ai.motoria.ai.integration.LlmPort;
import ai.motoria.ai.integration.LlmRequest;
import ai.motoria.ai.integration.LlmResponse;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.MarketListing;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Wording of the recommendation (add-comparador-precio, design D7): the language model only words the explanation and
 * its answer is discarded, in favour of the fixed texts, when it fails or does not validate.
 */
class RecommendationServiceTest {

    private RecommendationService service;
    private LlmPort llmPort;
    private BuyerProfile buyer;
    private List<RankedRecommendation> ranked;

    @BeforeEach
    void setUp() {
        llmPort = mock(LlmPort.class);
        service = new RecommendationService();
        service.llmPort = llmPort;
        service.objectMapper = new ObjectMapper();
        service.provider = "openai-compatible";
        service.llmEnabled = true;
        service.maxOutputTokens = 1200;
        service.defaultCurrency = "CRC";
        buyer = new BuyerProfile(new BigDecimal("20000000"), null, "CRC", BuyerUsage.MIXED, Set.of(), null, null,
                null, null, null, null, "es");
        MarketListing listing = PricingFixtures.listing().year(2020).mileage(60000).price("15000000").build();
        ranked = new RecommendationRules(RecommendationParameters.defaults()).rank(buyer, List.of(listing),
                Map.of(listing.id(), PricingFixtures.estimate(PricePosition.WITHIN, ConfidenceLevel.HIGH)), Map.of(),
                2026);
    }

    private static LlmResponse answer(String content) {
        return new LlmResponse(content, "openai-compatible", "model-x", 100, 50, 10L);
    }

    @Test
    void shouldUseTheFixedTextsWithTheStubWithoutCallingTheModel() {
        service.provider = "stub";

        RecommendationService.Wording wording = service.word(buyer, ranked);

        assertEquals(RecommendationService.SOURCE_TEMPLATE, wording.source());
        assertEquals("LLM_NOT_CONFIGURED", wording.failure());
        assertTrue(wording.texts().get(0).startsWith("1. Toyota RAV4 2020"));
        verify(llmPort, never()).complete(any());
    }

    @Test
    void shouldUseTheModelTextWhenItValidates() {
        when(llmPort.complete(any(LlmRequest.class))).thenReturn(answer("""
                {"summary": "Una opcion dentro de su presupuesto.",
                 "items": [{"ref": "L1", "text": "El Toyota RAV4 2020 tiene 60000 km y un precio dentro del rango."}]}
                """));

        RecommendationService.Wording wording = service.word(buyer, ranked);

        assertEquals(RecommendationService.SOURCE_MODEL, wording.source());
        assertEquals("Una opcion dentro de su presupuesto.", wording.summary());
        assertEquals(List.of("El Toyota RAV4 2020 tiene 60000 km y un precio dentro del rango."), wording.texts());
    }

    @Test
    void shouldFallBackToTheFixedTextsWhenTheModelAddsFacts() {
        when(llmPort.complete(any(LlmRequest.class))).thenReturn(answer("""
                {"summary": "Una opcion.",
                 "items": [{"ref": "L1", "text": "El Toyota RAV4 consume 18 km por litro."}]}
                """));

        RecommendationService.Wording wording = service.word(buyer, ranked);

        assertEquals(RecommendationService.SOURCE_TEMPLATE, wording.source());
        assertEquals(AiErrorCodes.AI_OUTPUT_INVALID + ":ITEM_NEW_NUMBER", wording.failure());
        assertTrue(wording.texts().get(0).startsWith("1. Toyota RAV4 2020"));
    }

    @Test
    void shouldFallBackToTheFixedTextsWhenTheModelFails() {
        when(llmPort.complete(any(LlmRequest.class)))
                .thenThrow(new LlmUnavailableException(AiErrorCodes.AI_UNAVAILABLE, "down"));

        RecommendationService.Wording wording = service.word(buyer, ranked);

        assertEquals(RecommendationService.SOURCE_TEMPLATE, wording.source());
        assertEquals(AiErrorCodes.AI_UNAVAILABLE, wording.failure());
    }

    @Test
    void modelInputShouldUseOpaqueRefsAndNoIds() {
        List<RecommendationExplanationValidator.ItemFacts> facts = new java.util.ArrayList<>();

        String input = service.modelInput(buyer, ranked, facts);

        assertTrue(input.contains("L1"));
        assertFalse(input.contains(ranked.get(0).listing().id().toString()), "listing ids never reach the model");
        assertFalse(input.contains("sponsored"), "sponsorship never reaches the model");
        assertEquals("L1", facts.get(0).ref());
    }

    @Test
    void shouldRejectABudgetRangeTheWrongWayRound() {
        PricingRequests.Recommend request = new PricingRequests.Recommend(new BigDecimal("5000000"),
                new BigDecimal("9000000"), "CRC", BuyerUsage.CITY, null, null, null, null, null, null, null, "es");

        assertThrows(InvalidRequestException.class, () -> service.profile(request));
    }
}
