package ai.motoria.financing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.domain.BuyerProfile;
import ai.motoria.financing.domain.DebtCapacity.Budget;
import ai.motoria.financing.domain.LoanComparison;
import ai.motoria.financing.domain.LoanComparison.Evaluation;
import ai.motoria.financing.domain.LoanComparison.Sort;
import ai.motoria.financing.domain.LoanProduct;
import ai.motoria.financing.domain.ReferenceRate;
import ai.motoria.financing.domain.ReferenceRateCode;
import ai.motoria.financing.domain.TransferTariff.Breakdown;
import ai.motoria.financing.dto.ComparisonViews.ComparisonRequest;
import ai.motoria.financing.dto.ComparisonViews.ComparisonView;
import ai.motoria.financing.dto.ComparisonViews.OfferView;
import ai.motoria.financing.dto.ComparisonViews.ReferenceRateRequest;
import ai.motoria.financing.dto.ComparisonViews.ReferenceRateView;
import ai.motoria.financing.dto.ComparisonViews.SuggestionView;
import ai.motoria.financing.dto.ComparisonViews.TransferView;
import ai.motoria.financing.dto.ComparisonViews.YearView;
import ai.motoria.financing.dto.FinancingViews.CapacityView;
import ai.motoria.financing.exception.FinancingErrorCodes;
import ai.motoria.financing.repository.BankRepository;
import ai.motoria.financing.repository.LoanProductRepository;
import ai.motoria.financing.repository.ReferenceRateRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The credit comparison (add-comparador-credito): every active product of every active bank, with conditions in force,
 * applied to the same price, down payment, term and currency. Public; a signed-in buyer with a financial profile also
 * gets the debt capacity of each offer. Simulating never consults the credit bureau and is not an offer: the buyer
 * chooses a product and sends the request to that bank (CreditStudyService#apply).
 */
@ApplicationScoped
public class CreditComparisonService {

    static final BigDecimal DEFAULT_DOWN_PAYMENT_PCT = BigDecimal.valueOf(20);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    LoanProductRepository productRepository;

    @Inject
    BankRepository bankRepository;

    @Inject
    ReferenceRateRepository referenceRateRepository;

    @Inject
    TransferCostEstimator transferCostEstimator;

    @Inject
    ExchangeRate exchangeRate;

    @Inject
    CurrentUser currentUser;

    @Inject
    BuyerProfileService profileService;

    @Transactional
    public ComparisonView compare(ComparisonRequest request) {
        String currency = request.currency();
        ListingSaleSnapshot listing = request.listingId() == null ? null : publishedListing(request.listingId());
        BigDecimal price = comparedPrice(listing, request).setScale(2, RoundingMode.HALF_UP);
        Integer vehicleYear = listing != null && listing.modelYear() != null ? listing.modelYear() : request.vehicleYear();
        BigDecimal down = downPayment(request, price);
        if (down.compareTo(price) >= 0) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_DOWN_PAYMENT_INVALID,
                    "The down payment must be less than the price");
        }
        BigDecimal downPct = down.multiply(HUNDRED).divide(price, 2, RoundingMode.HALF_UP);
        LocalDate today = LocalDate.now(CreditStudyService.COSTA_RICA);
        int year = today.getYear();

        // The transfer, estimated in colones on the sale price (the fiscal value is not known here).
        BigDecimal priceCrc = exchangeRate.convert(price, currency, "CRC");
        Optional<TransferCostEstimator.Estimate> transfer = transferCostEstimator.estimate(priceCrc, null);

        Map<UUID, Bank> banks = bankRepository.all().stream()
                .collect(Collectors.toMap(Bank::getId, Function.identity()));
        Map<ReferenceRateCode, BigDecimal> references = referenceRateRepository.all().stream()
                .collect(Collectors.toMap(ReferenceRate::getCode, ReferenceRate::getRate));
        Optional<BuyerProfile> profile = currentUser.optionalId().flatMap(profileService::profileOf);

        List<Evaluation> evaluations = new ArrayList<>();
        for (LoanProduct product : productRepository.offered()) {
            if (!product.isValidOn(today)) {
                continue;
            }
            String to = product.getCurrency();
            BigDecimal transferEstimate = transfer
                    .map(estimate -> exchangeRate.convert(estimate.breakdown().total(), "CRC", to)).orElse(null);
            LoanComparison.Input input = new LoanComparison.Input(currency, exchangeRate.convert(price, currency, to),
                    exchangeRate.convert(down, currency, to), request.termMonths(), vehicleYear, year,
                    transferEstimate);
            Bank bank = banks.get(product.getBankId());
            BigDecimal reference = product.getReferenceRate() == null ? null
                    : references.get(product.getReferenceRate());
            evaluations.add(LoanComparison.evaluate(product, bank == null ? null : bank.getName(), input, reference));
        }
        Sort sort = request.sort() == null ? Sort.TOTAL_COST : request.sort();
        List<Evaluation> ranked = LoanComparison.rank(evaluations, sort,
                e -> exchangeRate.convert(e.totalCost(), e.product().getCurrency(), currency),
                e -> exchangeRate.convert(e.monthlyPayment(), e.product().getCurrency(), currency));

        BigDecimal lowestCost = ranked.stream().filter(Evaluation::qualifies).map(Evaluation::totalCost)
                .min(Comparator.naturalOrder()).orElse(null);
        long qualifyingCount = ranked.stream().filter(Evaluation::qualifies).count();
        List<OfferView> offers = ranked.stream()
                .map(e -> offer(e, qualifyingCount > 1 && e.qualifies() && e.totalCost().compareTo(lowestCost) == 0,
                        profile.orElse(null)))
                .toList();
        BigDecimal lowestPayment = ranked.stream().filter(Evaluation::qualifies).map(Evaluation::monthlyPayment)
                .min(Comparator.naturalOrder()).orElse(null);
        Instant updated = ranked.stream().map(e -> e.product().getConditionsUpdatedAt()).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(null);
        int transferIncluded = (int) ranked.stream().filter(Evaluation::qualifies)
                .filter(e -> e.product().isTransferIncluded()).count();

        BigDecimal listingDown = null;
        if (listing != null) {
            // Rounded up so that, converted back to the product currency, it still meets the product's minimum.
            listingDown = currency.equals(listing.currency()) ? down
                    : ExchangeRateRounding.up(down, currency, listing.currency(), exchangeRate.colonesPerDollar());
        }
        return new ComparisonView(listing == null ? null : listing.listingId(),
                listing == null ? null : CreditStudyService.title(listing), vehicleYear,
                listing == null ? null : listing.currency(), listingDown, currency, price, down, downPct,
                price.subtract(down), request.termMonths(), sort, exchangeRate.colonesPerDollar(),
                transfer.map(CreditComparisonService::transferView).orElse(null), (int) qualifyingCount,
                ranked.size(), transferIncluded, lowestPayment, LoanComparison.savings(ranked), updated,
                currentUser.optionalId().isPresent(), profile.isPresent(), offers);
    }

    // ---------- backoffice: reference rates ----------

    @Transactional
    public List<ReferenceRateView> referenceRates() {
        return referenceRateRepository.all().stream().map(CreditComparisonService::view).toList();
    }

    @Transactional
    @Audited
    public ReferenceRateView saveReferenceRate(ReferenceRateCode code, ReferenceRateRequest request) {
        String source = FinancingViewMapper.blankToNull(request.source());
        ReferenceRate rate = referenceRateRepository.findByIdOptional(code).orElse(null);
        if (rate == null) {
            rate = new ReferenceRate(code, request.rate(), request.asOf(), source);
            referenceRateRepository.persist(rate);
        } else {
            rate.update(request.rate(), request.asOf(), source);
        }
        referenceRateRepository.flush();
        return view(rate);
    }

    // ---------- internals ----------

    private static BigDecimal downPayment(ComparisonRequest request, BigDecimal price) {
        if (request.downPaymentPct() != null) {
            return price.multiply(request.downPaymentPct()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        }
        if (request.downPayment() != null) {
            return request.downPayment().setScale(2, RoundingMode.HALF_UP);
        }
        return price.multiply(DEFAULT_DOWN_PAYMENT_PCT).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    private OfferView offer(Evaluation e, boolean lowest, BuyerProfile profile) {
        LoanProduct p = e.product();
        SuggestionView suggestion = e.suggestion() == null ? null
                : new SuggestionView(e.suggestion().downPaymentPct(), e.suggestion().downPayment(),
                e.suggestion().termMonths(), e.suggestion().currency(), e.suggestion().monthlyPayment());
        List<YearView> years = e.cost().years().stream()
                .map(y -> new YearView(y.year(), y.annualRate(), y.monthlyPayment(), y.paid(), y.interest(),
                        y.principal(), y.balance(), y.estimated()))
                .toList();
        CapacityView capacity = profile == null || !e.qualifies() ? null
                : CreditSimulator.capacity(p, e.price(), e.termMonths(), e.monthlyPayment(),
                budget(profile, p.getCurrency()));
        return new OfferView(p.getId(), p.getBankId(), e.bankName(), p.getName(), p.getKind(), p.getCurrency(),
                p.getAnnualRate(), p.getRateType(), p.getFixedRateYears(), p.getReferenceRate(),
                p.getReferenceMargin(), e.referenceValue(), e.laterRate(), p.getMinDownPaymentPct(),
                p.getMinTermMonths(), p.getMaxTermMonths(), p.getMinAmount(), p.getMaxAmount(),
                p.getMaxVehicleAgeYears(), p.getMinEmploymentMonths(), p.getOriginationFeePct(),
                p.isTransferIncluded(), p.getInsurance(), p.getPrepaymentPenaltyPct(), p.getPrepaymentPenaltyYears(),
                p.getPurchaseOptionPct(), p.getNotes(), p.getConditionsUpdatedAt(), p.getValidUntil(), e.price(),
                e.downPayment(), e.loanAmount(), e.termMonths(), e.monthlyPayment(), e.cost().laterPayment(),
                e.cost().installmentsTotal(), e.cost().totalInterest(), e.originationFee(), e.transferAdded(),
                e.purchaseOption(), e.totalCost(), e.qualifies(), e.reasons(), suggestion, lowest, years, capacity);
    }

    private Budget budget(BuyerProfile profile, String currency) {
        String from = profile.getCurrency();
        return new Budget(exchangeRate.convert(profile.totalIncome(), from, currency),
                exchangeRate.convert(profile.getMonthlyExpenses(), from, currency),
                exchangeRate.convert(profile.getMonthlyDebtPayments(), from, currency));
    }

    private static TransferView transferView(TransferCostEstimator.Estimate estimate) {
        Breakdown b = estimate.breakdown();
        return new TransferView(b.base(), b.notaryFees(), b.notaryVat(), b.transferTax(), b.registryAndStamps(),
                b.total(), estimate.validFrom(), estimate.source());
    }

    private static ReferenceRateView view(ReferenceRate rate) {
        return new ReferenceRateView(rate.getCode(), rate.getRate(), rate.getAsOf(), rate.getSource(),
                rate.getUpdatedAt());
    }

    /**
     * The price compared, in the request currency: the typed one without a listing; the listing price otherwise.
     * «Precio a consultar»: the listing price is never used for a buyer (the result would reveal it); the buyer types
     * the agreed price (in the request currency) or gets CREDIT_PRICE_REQUIRED (400). The seller and the backoffice
     * may use the stored price.
     */
    BigDecimal comparedPrice(ListingSaleSnapshot listing, ComparisonRequest request) {
        if (listing == null) {
            return request.price();
        }
        if (listing.priceOnRequest()) {
            if (request.price() != null && request.price().signum() > 0) {
                return request.price();
            }
            boolean privileged = currentUser.isBackoffice()
                    || currentUser.optionalId().map(listing.sellerId()::equals).orElse(false);
            if (!privileged) {
                throw new InvalidRequestException(FinancingErrorCodes.CREDIT_PRICE_REQUIRED,
                        "The price of this listing is on request: type the agreed price");
            }
        }
        return exchangeRate.convert(listing.price(), listing.currency(), request.currency());
    }

    private ListingSaleSnapshot publishedListing(UUID listingId) {
        return listingSalePort.findSale(listingId)
                .filter(ListingSaleSnapshot::isPublished)
                .filter(sale -> sale.price() != null && sale.price().signum() > 0)
                .orElseThrow(() -> new NotFoundException(FinancingErrorCodes.CREDIT_LISTING_NOT_AVAILABLE,
                        "The listing is not available"));
    }

    /** Conversion rounded up to the cent. */
    static final class ExchangeRateRounding {

        private ExchangeRateRounding() {
        }

        static BigDecimal up(BigDecimal amount, String from, String to, BigDecimal colonesPerDollar) {
            if ("USD".equals(from) && "CRC".equals(to)) {
                return amount.multiply(colonesPerDollar).setScale(2, RoundingMode.CEILING);
            }
            if ("CRC".equals(from) && "USD".equals(to)) {
                return amount.divide(colonesPerDollar, 2, RoundingMode.CEILING);
            }
            return amount;
        }
    }
}
