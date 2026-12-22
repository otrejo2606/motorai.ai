package ai.motoria.financing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.dto.ComparisonViews.ComparisonRequest;
import ai.motoria.financing.exception.FinancingErrorCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * «Precio a consultar» (add-gama-alta-coleccion): the simulation, the comparison and the request never run on the
 * hidden price for a buyer; the buyer types the agreed price or gets CREDIT_PRICE_REQUIRED (400). Fictitious data.
 */
class PriceOnRequestFinancingTest {

    private static final BigDecimal HIDDEN = new BigDecimal("10800000.00");

    private final UUID sellerId = UUID.randomUUID();
    private final UUID buyerId = UUID.randomUUID();
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private CreditStudyService study;
    private CreditComparisonService comparison;

    @BeforeEach
    void setUp() {
        study = new CreditStudyService();
        study.currentUser = currentUser;
        comparison = new CreditComparisonService();
        comparison.currentUser = currentUser;
        ExchangeRate rate = new ExchangeRate();
        rate.colonesPerDollar = new BigDecimal("505.00");
        comparison.exchangeRate = rate;
        when(currentUser.optionalId()).thenReturn(Optional.of(buyerId));
    }

    @Test
    void buyerWithoutATypedPriceGetsPriceRequired() {
        InvalidRequestException simulation = assertThrows(InvalidRequestException.class,
                () -> study.buyerPrice(listing(true), null));
        assertEquals(FinancingErrorCodes.CREDIT_PRICE_REQUIRED, simulation.getCode());
        assertEquals(400, simulation.getStatus());

        InvalidRequestException compared = assertThrows(InvalidRequestException.class,
                () -> comparison.comparedPrice(listing(true), request(null)));
        assertEquals(FinancingErrorCodes.CREDIT_PRICE_REQUIRED, compared.getCode());
    }

    @Test
    void buyerRunsOnTheTypedPriceNeverOnTheHiddenOne() {
        BigDecimal typed = new BigDecimal("9500000");

        assertEquals(typed, study.buyerPrice(listing(true), typed));
        assertEquals(typed, comparison.comparedPrice(listing(true), request(typed)));
    }

    @Test
    void sellerAndBackofficeMayUseTheStoredPrice() {
        when(currentUser.optionalId()).thenReturn(Optional.of(sellerId));
        assertEquals(HIDDEN, study.buyerPrice(listing(true), null));

        when(currentUser.optionalId()).thenReturn(Optional.of(buyerId));
        when(currentUser.isBackoffice()).thenReturn(true);
        assertEquals(HIDDEN, comparison.comparedPrice(listing(true), request(null)));
    }

    @Test
    void aPublicPriceKeepsWorkingAsBefore() {
        assertEquals(HIDDEN, study.buyerPrice(listing(false), new BigDecimal("1")));
        assertEquals(HIDDEN, comparison.comparedPrice(listing(false), request(null)));
    }

    private ListingSaleSnapshot listing(boolean priceOnRequest) {
        return new ListingSaleSnapshot(UUID.randomUUID(), sellerId, UUID.randomUUID(), "CR", ListingStatus.PUBLISHED,
                "BMW X5", "BMW", "X5", 2022, HIDDEN, "CRC", false, null, priceOnRequest);
    }

    private static ComparisonRequest request(BigDecimal price) {
        return new ComparisonRequest(UUID.randomUUID(), price, "CRC", new BigDecimal("20"), null, 60, null, null);
    }
}
