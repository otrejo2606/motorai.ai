package ai.motoria.financing.service;

import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.domain.BuyerProfile;
import ai.motoria.financing.domain.EmploymentType;
import ai.motoria.financing.domain.LoanProduct;
import ai.motoria.financing.domain.LoanTerms;
import ai.motoria.financing.domain.RateType;
import ai.motoria.financing.dto.AffordabilityViews.AffordabilityRequest;
import ai.motoria.financing.dto.AffordabilityViews.AffordabilityView;
import ai.motoria.financing.dto.AffordabilityViews.Basis;
import ai.motoria.financing.repository.BankRepository;
import ai.motoria.financing.repository.LoanProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-que-carro-me-alcanza: the best product decides the most expensive car. Fictitious banks and amounts. */
class AffordabilityServiceTest {

    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final LoanProductRepository products = mock(LoanProductRepository.class);
    private final BankRepository banks = mock(BankRepository.class);
    private final BuyerProfileService profiles = mock(BuyerProfileService.class);
    private final Bank austral = Bank.register("Banco Austral", "credito@austral.example", null);
    private final Bank norte = Bank.register("Banco Norte", "credito@norte.example", null);
    private final UUID buyerId = UUID.randomUUID();
    private AffordabilityService service;

    @BeforeEach
    void setUp() {
        service = new AffordabilityService();
        service.currentUser = currentUser;
        service.productRepository = products;
        service.bankRepository = banks;
        service.profileService = profiles;
        ExchangeRate rate = new ExchangeRate();
        rate.colonesPerDollar = new BigDecimal("505.00");
        service.exchangeRate = rate;
        when(currentUser.optionalId()).thenReturn(Optional.empty());
        when(banks.all()).thenReturn(List.of(austral, norte));
        when(products.offered()).thenReturn(List.of(product(norte, "12"), product(austral, "0")));
    }

    /** Zero rate keeps the arithmetic exact. 20 % minimum down payment, 12 to 96 months, 40 % debt ratio. */
    private static LoanProduct product(Bank bank, String rate) {
        return LoanProduct.create(bank.getId(), new LoanTerms("Crédito Auto", "CRC", new BigDecimal(rate),
                RateType.FIXED, new BigDecimal("20"), 12, 96, new BigDecimal("40"), BigDecimal.ZERO, null, null, null,
                null, true, null));
    }

    @Test
    void theTypedInstallmentFindsTheBestProductWithoutASession() {
        AffordabilityView view = service.affordability(new AffordabilityRequest("CRC", new BigDecimal("3000000"), 60,
                new BigDecimal("200000")));
        assertEquals(Basis.PAYMENT, view.basis());
        assertFalse(view.signedIn());
        assertEquals(new BigDecimal("15000000"), view.maxPrice());
        assertEquals(new BigDecimal("12000000.00"), view.loanAmount());
        assertEquals(new BigDecimal("200000.00"), view.monthlyPayment());
        assertEquals("Banco Austral", view.bankName());
        assertEquals(0, BigDecimal.ZERO.compareTo(view.annualRate()));
        assertEquals(2, view.productCount());
        assertNull(view.minModelYear(), "the products have no vehicle age limit");
    }

    @Test
    void theChosenProductGivesTheOldestModelYearItFinances() {
        LoanProduct aged = LoanProduct.create(austral.getId(), new LoanTerms("Crédito Auto", "CRC", BigDecimal.ZERO,
                RateType.FIXED, new BigDecimal("20"), 12, 96, new BigDecimal("40"), BigDecimal.ZERO, null, null, 15,
                null, true, null));
        when(products.offered()).thenReturn(List.of(aged));
        AffordabilityView view = service.affordability(new AffordabilityRequest("CRC", new BigDecimal("3000000"), 72,
                new BigDecimal("200000")));
        int year = java.time.LocalDate.now(CreditStudyService.COSTA_RICA).getYear();
        assertEquals(Integer.valueOf(year + 6 - 15), view.minModelYear());
    }

    @Test
    void aBudgetInDollarsIsConvertedWithTheComparisonRate() {
        // $400 a month and $6 000 down are ₡202 000 and ₡3 030 000 at ₡505: up to ₡15 150 000, that is $30 000.
        AffordabilityView view = service.affordability(new AffordabilityRequest("USD", new BigDecimal("6000"), 60,
                new BigDecimal("400")));
        assertEquals(new BigDecimal("30000"), view.maxPrice());
        assertEquals("CRC", view.productCurrency());
        assertEquals(new BigDecimal("505.00"), view.exchangeRate());
    }

    @Test
    void withoutAnInstallmentTheProfileGivesTheDebtCapacity() {
        when(currentUser.optionalId()).thenReturn(Optional.of(buyerId));
        BuyerProfile profile = BuyerProfile.create(buyerId);
        // 40 % of ₡1 000 000 minus ₡100 000 of debts: ₡300 000 a month.
        profile.update("CRC", new BigDecimal("1000000"), null, new BigDecimal("300000"), new BigDecimal("100000"),
                EmploymentType.SALARIED, 24);
        when(profiles.profileOf(buyerId)).thenReturn(Optional.of(profile));

        AffordabilityView view = service.affordability(new AffordabilityRequest("CRC", new BigDecimal("5000000"), 60,
                null));
        assertEquals(Basis.PROFILE, view.basis());
        assertTrue(view.hasProfile());
        assertEquals(new BigDecimal("300000.00"), view.maxMonthlyPayment());
        assertEquals(new BigDecimal("23000000"), view.maxPrice());
        assertEquals(new BigDecimal("18000000.00"), view.loanAmount());
    }

    @Test
    void withoutAnInstallmentOrAProfileNothingIsComputed() {
        AffordabilityView view = service.affordability(new AffordabilityRequest("CRC", new BigDecimal("3000000"), 60,
                null));
        assertEquals(Basis.NONE, view.basis());
        assertFalse(view.hasProfile());
        assertNull(view.maxPrice());
        verify(products, never()).offered();
    }

    @Test
    void noProductFinancesATermOutOfEveryRange() {
        AffordabilityView view = service.affordability(new AffordabilityRequest("CRC", new BigDecimal("3000000"), 120,
                new BigDecimal("200000")));
        assertEquals(Basis.PAYMENT, view.basis());
        assertNull(view.maxPrice());
        assertNull(view.bankName());
        assertEquals(new BigDecimal("200000"), view.maxMonthlyPayment());
    }
}
