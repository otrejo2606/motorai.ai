package ai.motoria.financing.service;

import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.domain.Affordability;
import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.domain.BuyerProfile;
import ai.motoria.financing.domain.DebtCapacity;
import ai.motoria.financing.domain.DebtCapacity.Budget;
import ai.motoria.financing.domain.LoanProduct;
import ai.motoria.financing.dto.AffordabilityViews.AffordabilityRequest;
import ai.motoria.financing.dto.AffordabilityViews.AffordabilityView;
import ai.motoria.financing.dto.AffordabilityViews.Basis;
import ai.motoria.financing.repository.BankRepository;
import ai.motoria.financing.repository.LoanProductRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * «¿Qué carro me alcanza?» (add-que-carro-me-alcanza): the most expensive car the buyer can finance with the products
 * the comparison offers (active products of active banks, conditions in force), at each product's initial rate, the
 * same rate the comparison uses for the first installment. The installment is the one the buyer types or, without
 * one, the debt capacity of the financial profile ({@link DebtCapacity#maxPayment}, the same the comparison shows).
 * Public, like the comparison; it never consults the credit bureau and is not an offer.
 */
@ApplicationScoped
public class AffordabilityService {

    @Inject
    LoanProductRepository productRepository;

    @Inject
    BankRepository bankRepository;

    @Inject
    ExchangeRate exchangeRate;

    @Inject
    CurrentUser currentUser;

    @Inject
    BuyerProfileService profileService;

    private record Candidate(LoanProduct product, Affordability.Limit limit, BigDecimal installmentBudget,
                             BigDecimal maxPrice) {
    }

    @Transactional
    public AffordabilityView affordability(AffordabilityRequest request) {
        String currency = request.currency();
        BigDecimal down = request.downPayment().setScale(2, RoundingMode.HALF_UP);
        boolean signedIn = currentUser.optionalId().isPresent();
        Optional<BuyerProfile> profile = currentUser.optionalId().flatMap(profileService::profileOf);
        Basis basis;
        if (request.monthlyPayment() != null) {
            basis = Basis.PAYMENT;
        } else if (profile.isPresent()) {
            basis = Basis.PROFILE;
        } else {
            basis = Basis.NONE;
        }
        BigDecimal rate = exchangeRate.colonesPerDollar();
        if (basis == Basis.NONE) {
            return new AffordabilityView(currency, down, request.termMonths(), basis, signedIn, false, null, null,
                    null, null, null, null, null, null, null, rate, 0, null);
        }

        LocalDate today = LocalDate.now(CreditStudyService.COSTA_RICA);
        Candidate best = null;
        int considered = 0;
        for (LoanProduct product : productRepository.offered()) {
            if (!product.isValidOn(today)) {
                continue;
            }
            considered++;
            String to = product.getCurrency();
            BigDecimal installment = basis == Basis.PAYMENT
                    ? exchangeRate.convert(request.monthlyPayment(), currency, to)
                    : DebtCapacity.maxPayment(budget(profile.get(), to), product.getMaxDebtRatioPct());
            Optional<Affordability.Limit> limit = Affordability.forProduct(product, installment,
                    exchangeRate.convert(down, currency, to), request.termMonths());
            if (limit.isEmpty()) {
                continue;
            }
            BigDecimal maxPrice = exchangeRate.convert(limit.get().maxPrice(), to, currency)
                    .setScale(0, RoundingMode.DOWN);
            Candidate candidate = new Candidate(product, limit.get(), installment, maxPrice);
            if (best == null || better(candidate, best)) {
                best = candidate;
            }
        }
        if (best == null) {
            return new AffordabilityView(currency, down, request.termMonths(), basis, signedIn, profile.isPresent(),
                    null, null, basis == Basis.PAYMENT ? request.monthlyPayment() : null, null, null, null, null,
                    null, null, rate, considered, null);
        }
        LoanProduct product = best.product();
        String from = product.getCurrency();
        Map<UUID, Bank> banks = bankRepository.all().stream()
                .collect(Collectors.toMap(Bank::getId, Function.identity()));
        Bank bank = banks.get(product.getBankId());
        BigDecimal budgetInRequest = basis == Basis.PAYMENT ? request.monthlyPayment()
                : exchangeRate.convert(best.installmentBudget(), from, currency);
        return new AffordabilityView(currency, down, request.termMonths(), basis, signedIn, profile.isPresent(),
                best.maxPrice(), exchangeRate.convert(best.limit().loanAmount(), from, currency), budgetInRequest,
                exchangeRate.convert(best.limit().monthlyPayment(), from, currency), product.getAnnualRate(),
                product.getId(), bank == null ? null : bank.getName(), product.getName(), from, rate, considered,
                Affordability.minModelYear(product.getMaxVehicleAgeYears(), request.termMonths(), today.getYear()));
    }

    /** The higher price wins; on a tie, the lower rate. */
    private static boolean better(Candidate candidate, Candidate best) {
        int byPrice = candidate.maxPrice().compareTo(best.maxPrice());
        if (byPrice != 0) {
            return byPrice > 0;
        }
        return candidate.product().getAnnualRate().compareTo(best.product().getAnnualRate()) < 0;
    }

    /** The profile in the product currency, the same conversion the comparison applies. */
    private Budget budget(BuyerProfile profile, String currency) {
        String from = profile.getCurrency();
        return new Budget(exchangeRate.convert(profile.totalIncome(), from, currency),
                exchangeRate.convert(profile.getMonthlyExpenses(), from, currency),
                exchangeRate.convert(profile.getMonthlyDebtPayments(), from, currency));
    }
}
