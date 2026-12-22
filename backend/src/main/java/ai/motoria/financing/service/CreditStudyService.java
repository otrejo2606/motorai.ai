package ai.motoria.financing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.exception.QuotaExceededException;
import ai.motoria.common.port.ListingContactGates;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.domain.Amortization;
import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.domain.BuyerProfile;
import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.domain.CreditApplicationStatus;
import ai.motoria.financing.domain.DebtCapacity.Budget;
import ai.motoria.financing.domain.LoanProduct;
import ai.motoria.financing.dto.FinancingViews.ApplicationRequest;
import ai.motoria.financing.dto.FinancingViews.ApplicationView;
import ai.motoria.financing.dto.FinancingViews.BankApplicationView;
import ai.motoria.financing.dto.FinancingViews.BuyerContact;
import ai.motoria.financing.dto.FinancingViews.DecisionRequest;
import ai.motoria.financing.dto.FinancingViews.OversightItem;
import ai.motoria.financing.dto.FinancingViews.ScheduleRow;
import ai.motoria.financing.dto.FinancingViews.ScheduleView;
import ai.motoria.financing.dto.FinancingViews.SimulationOption;
import ai.motoria.financing.dto.FinancingViews.SimulationRequest;
import ai.motoria.financing.dto.FinancingViews.SimulationView;
import ai.motoria.financing.exception.FinancingErrorCodes;
import ai.motoria.financing.repository.BankOperatorRepository;
import ai.motoria.financing.repository.BankRepository;
import ai.motoria.financing.repository.CreditApplicationRepository;
import ai.motoria.financing.repository.LoanProductRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The credit study (add-estudio-crediticio D4, D5): simulation of every bank product on a car, amortization table,
 * prequalification requests to the banks the buyer chooses, and the bank's decision. Motoria never approves or
 * declines a loan and never consults the SUGEF credit bureau.
 */
@ApplicationScoped
public class CreditStudyService {

    static final ZoneId COSTA_RICA = ZoneId.of("America/Costa_Rica");
    static final int MAX_REQUESTS_PER_DAY = 10;
    static final int REQUIRED_IDENTITY_RANK = 2;

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    LoanProductRepository productRepository;

    @Inject
    BankRepository bankRepository;

    @Inject
    BankOperatorRepository operatorRepository;

    @Inject
    CreditApplicationRepository applicationRepository;

    @Inject
    BuyerProfileService profileService;

    @Inject
    BankCatalogService catalogService;

    @Inject
    ExchangeRate exchangeRate;

    @Inject
    NotificationPort notificationPort;

    @Inject
    UserContactPort userContactPort;

    @Inject
    CurrentUser currentUser;

    /** add-gama-alta-coleccion: «Solo compradores verificados». */
    @Inject
    ListingContactGates contactGates;

    @Inject
    LeadQualifier leadQualifier;

    // ---------- simulation (public; capacity only for a signed-in buyer with a profile) ----------

    @Transactional
    public SimulationView simulate(SimulationRequest request) {
        ListingSaleSnapshot listing = publishedListing(request.listingId());
        BigDecimal price = buyerPrice(listing, request.price());
        if (request.downPayment().compareTo(price) >= 0) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_DOWN_PAYMENT_INVALID,
                    "The down payment must be less than the price");
        }
        Optional<UUID> userId = currentUser.optionalId();
        Optional<BuyerProfile> profile = userId.flatMap(profileService::profileOf);
        Map<UUID, Bank> banks = banks();
        int year = LocalDate.now(COSTA_RICA).getYear();
        List<SimulationOption> options = productRepository.offered().stream()
                .map(product -> option(product, banks.get(product.getBankId()), listing, price, request.downPayment(),
                        request.termMonths(), year, profile.orElse(null)))
                .toList();
        return new SimulationView(listing.listingId(), title(listing), listing.modelYear(), price,
                listing.currency(), request.downPayment(), request.termMonths(), exchangeRate.colonesPerDollar(),
                userId.isPresent(), profile.isPresent(), options);
    }

    @Transactional
    public ScheduleView schedule(UUID productId, BigDecimal loanAmount, int termMonths) {
        LoanProduct product = catalogService.product(productId);
        if (loanAmount == null || loanAmount.signum() <= 0 || loanAmount.compareTo(new BigDecimal("1000000000000")) >= 0
                || termMonths < 1 || termMonths > 120) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_TERMS_NOT_MET,
                    "The amount must be positive and the term between 1 and 120 months");
        }
        Amortization.Schedule schedule = Amortization.schedule(loanAmount, product.getAnnualRate(), termMonths);
        List<ScheduleRow> rows = schedule.rows().stream()
                .map(row -> new ScheduleRow(row.period(), row.payment(), row.interest(), row.principal(), row.balance()))
                .toList();
        BigDecimal fee = product.originationFee(schedule.loanAmount());
        return new ScheduleView(product.getId(), product.getCurrency(), schedule.loanAmount(), termMonths,
                product.getAnnualRate(), schedule.monthlyPayment(), fee, schedule.totalInterest(),
                schedule.totalPaid().add(fee), rows);
    }

    // ---------- buyer ----------

    @Transactional
    public List<ApplicationView> myApplications() {
        Map<UUID, Bank> banks = banks();
        return applicationRepository.forBuyer(currentUser.id()).stream()
                .map(application -> view(application, banks))
                .toList();
    }

    @Transactional
    @Audited
    public ApplicationView apply(ApplicationRequest request) {
        UUID buyerId = currentUser.id();
        ListingSaleSnapshot listing = publishedListing(request.listingId());
        if (listing.sellerId().equals(buyerId)) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_OWN_LISTING, "You cannot finance your own car");
        }
        if (contactGates != null) {
            contactGates.requireBuyerAllowed(listing.listingId(), buyerId);
        }
        int identityRank = profileService.identityRank(buyerId);
        if (identityRank < REQUIRED_IDENTITY_RANK) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_IDENTITY_REQUIRED,
                    "A verified identity is required to send a request to a bank");
        }
        BuyerProfile profile = profileService.profileOf(buyerId)
                .orElseThrow(() -> new BusinessRuleException(FinancingErrorCodes.CREDIT_PROFILE_REQUIRED,
                        "Fill in your financial profile first"));
        if (!profileService.bankConsent(buyerId)) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_CONSENT_REQUIRED,
                    "The consent to share data with financial entities is required");
        }
        LoanProduct product = productRepository.findById(request.productId());
        Bank bank = product == null ? null : bankRepository.findById(product.getBankId());
        if (product == null || !product.isActive() || bank == null || !bank.isActive()) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_PRODUCT_NOT_AVAILABLE,
                    "The product is not available");
        }
        BigDecimal price = buyerPrice(listing, request.price());
        if (request.downPayment().compareTo(price) >= 0) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_DOWN_PAYMENT_INVALID,
                    "The down payment must be less than the price");
        }
        SimulationOption option = option(product, bank, listing, price, request.downPayment(), request.termMonths(),
                LocalDate.now(COSTA_RICA).getYear(), profile);
        if (!option.issues().isEmpty()) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_TERMS_NOT_MET,
                    "The request does not meet the conditions of the product",
                    option.issues().stream().map(Enum::name).toList());
        }
        if (applicationRepository.openExists(buyerId, listing.listingId(), bank.getId())) {
            throw new InvalidStateException(FinancingErrorCodes.CREDIT_APPLICATION_DUPLICATE,
                    "You already have an open request with this bank for this car");
        }
        if (applicationRepository.countSentSince(buyerId, Instant.now().minus(Duration.ofDays(1)))
                >= MAX_REQUESTS_PER_DAY) {
            throw new QuotaExceededException(FinancingErrorCodes.CREDIT_APPLICATION_LIMIT,
                    "At most " + MAX_REQUESTS_PER_DAY + " requests a day");
        }
        Budget budget = budget(profile, product.getCurrency());
        Instant now = Instant.now();
        CreditApplication application = CreditApplication.send(new CreditApplication.Snapshot(buyerId,
                listing.listingId(), bank.getId(), product.getId(), title(listing), listing.modelYear(),
                product.getCurrency(), option.price(), option.downPayment(), option.termMonths(),
                product.getAnnualRate(), option.monthlyPayment(), budget.monthlyIncome(), budget.monthlyExpenses(),
                budget.monthlyDebtPayments(), profile.getEmploymentType(), profile.getEmploymentMonths(),
                option.capacity().debtRatioPct(), option.capacity().result(), identityRank));
        // D9: qualified lead or not, with its reasons, its MOT code and its attribution window.
        leadQualifier.qualify(application, product, identityRank, true, now);
        applicationRepository.persist(application);
        applicationRepository.flush();
        for (UUID operator : operatorRepository.userIds(bank.getId())) {
            notificationPort.notify(operator, NotificationType.CREDIT_APPLICATION_RECEIVED,
                    "Nueva solicitud de crédito: " + application.getVehicleTitle(),
                    "Préstamo de " + money(application.getLoanAmount(), application.getCurrency()) + " a "
                            + application.getTermMonths() + " meses con " + product.getName()
                            + ". Revise el perfil y registre su decisión.",
                    "/bank/applications/" + application.getId());
        }
        return view(application, Map.of(bank.getId(), bank));
    }

    @Transactional
    @Audited
    public ApplicationView withdraw(UUID applicationId) {
        CreditApplication application = applicationRepository.findById(applicationId);
        if (application == null || !application.getBuyerId().equals(currentUser.id())) {
            throw new NotFoundException(FinancingErrorCodes.CREDIT_APPLICATION_NOT_FOUND, "Request not found");
        }
        try {
            application.withdraw(Instant.now());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(FinancingErrorCodes.CREDIT_APPLICATION_CLOSED, exception.getMessage());
        }
        return view(application, banks());
    }

    // ---------- bank ----------

    @Transactional
    public PageResponse<ApplicationView> bankApplications(CreditApplicationStatus status, int page, int size) {
        UUID bankId = catalogService.myBankId();
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        Map<UUID, Bank> banks = banks();
        int priorContactDays = leadQualifier.priorContactDays(bankId);
        List<ApplicationView> items = applicationRepository.forBank(bankId, status, safePage, safeSize).stream()
                .map(application -> view(application, banks, priorContactDays)).toList();
        return new PageResponse<>(items, safePage, safeSize, applicationRepository.countForBank(bankId, status));
    }

    /** Reading a request changes nothing (GET is safe); the portal puts it in review with {@link #startBankReview}. */
    @Transactional
    public BankApplicationView bankApplication(UUID applicationId) {
        return bankView(ownBankApplication(applicationId));
    }

    /** The bank opened a sent request: SENT → IN_REVIEW (idempotent for IN_REVIEW). */
    @Transactional
    @Audited
    public BankApplicationView startBankReview(UUID applicationId) {
        CreditApplication application = ownBankApplication(applicationId);
        if (application.getStatus() == CreditApplicationStatus.SENT) {
            application.startReview();
        }
        return bankView(application);
    }

    @Transactional
    @Audited
    public BankApplicationView decide(UUID applicationId, DecisionRequest request) {
        CreditApplication application = ownBankApplication(applicationId);
        UUID bankUser = currentUser.id();
        String note = FinancingViewMapper.blankToNull(request.note());
        try {
            switch (request.decision()) {
                case IN_REVIEW -> application.startReview();
                case PREAPPROVED -> application.preapprove(note, new CreditApplication.Offer(request.offeredRate(),
                        request.offeredTermMonths(), request.offeredAmount()), bankUser, Instant.now());
                case DECLINED -> application.decline(note, bankUser, Instant.now());
                default -> throw new BusinessRuleException(FinancingErrorCodes.CREDIT_DECISION_INVALID,
                        "The decision must be IN_REVIEW, PREAPPROVED or DECLINED");
            }
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(FinancingErrorCodes.CREDIT_APPLICATION_CLOSED, exception.getMessage());
        }
        if (request.decision() != CreditApplicationStatus.IN_REVIEW) {
            String bankName = bankRepository.findById(application.getBankId()).getName();
            boolean approved = request.decision() == CreditApplicationStatus.PREAPPROVED;
            notificationPort.notify(application.getBuyerId(), NotificationType.CREDIT_DECISION,
                    (approved ? "¡Precalificado! " : "Respuesta de ") + bankName + ": " + application.getVehicleTitle(),
                    approved
                            ? "El banco precalificó su solicitud. Revise las condiciones que le ofrece y "
                            + "coordine con el banco la formalización."
                            : "El banco no pudo precalificar esta solicitud. Puede probar con otra prima, otro plazo "
                            + "u otro banco.",
                    "/credit/applications");
        }
        return bankView(application);
    }

    // ---------- backoffice oversight ----------

    @Transactional
    public PageResponse<OversightItem> oversight(CreditApplicationStatus status, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        Map<UUID, Bank> banks = banks();
        List<OversightItem> items = applicationRepository.all(status, safePage, safeSize).stream()
                .map(a -> new OversightItem(a.getId(), nameOf(banks.get(a.getBankId())), a.getVehicleTitle(),
                        a.getCurrency(), a.getLoanAmount(), a.getTermMonths(), a.getCapacity(), a.getStatus(),
                        a.getSentAt(), a.getDecidedAt(), a.getMotCode(), a.isQualified(), a.qualificationReasons(),
                        a.getLeadStatus(), a.getLeadNote(), a.getPriorContactNote(), a.getPriorContactEvidence(),
                        a.getDisbursedAmount(), a.getFormalizedOn(), a.isIncludesInsurance()))
                .toList();
        return new PageResponse<>(items, safePage, safeSize, applicationRepository.countAll(status));
    }

    // ---------- internals ----------

    private SimulationOption option(LoanProduct product, Bank bank, ListingSaleSnapshot listing, BigDecimal listingPrice,
                                    BigDecimal downPayment, int termMonths, int year, BuyerProfile profile) {
        String currency = product.getCurrency();
        BigDecimal price = exchangeRate.convert(listingPrice, listing.currency(), currency);
        BigDecimal down = exchangeRate.convert(downPayment, listing.currency(), currency);
        return CreditSimulator.simulate(product, nameOf(bank), price, down, termMonths, listing.modelYear(), year,
                profile == null ? null : budget(profile, currency),
                profile == null ? null : profile.getEmploymentMonths());
    }

    private Budget budget(BuyerProfile profile, String currency) {
        String from = profile.getCurrency();
        return new Budget(exchangeRate.convert(profile.totalIncome(), from, currency),
                exchangeRate.convert(profile.getMonthlyExpenses(), from, currency),
                exchangeRate.convert(profile.getMonthlyDebtPayments(), from, currency));
    }

    /**
     * The price the simulation runs on, in the listing currency. «Precio a consultar»: the listing price is never used
     * for a buyer (the result would reveal it); the buyer types the agreed price or gets CREDIT_PRICE_REQUIRED (400).
     * The seller and the backoffice may use the stored price.
     */
    BigDecimal buyerPrice(ListingSaleSnapshot listing, BigDecimal typedPrice) {
        if (!listing.priceOnRequest()) {
            return listing.price();
        }
        if (typedPrice != null && typedPrice.signum() > 0) {
            return typedPrice;
        }
        boolean privileged = currentUser.isBackoffice()
                || currentUser.optionalId().map(listing.sellerId()::equals).orElse(false);
        if (privileged) {
            return listing.price();
        }
        throw new InvalidRequestException(FinancingErrorCodes.CREDIT_PRICE_REQUIRED,
                "The price of this listing is on request: type the agreed price");
    }

    private ListingSaleSnapshot publishedListing(UUID listingId) {
        return listingSalePort.findSale(listingId)
                .filter(ListingSaleSnapshot::isPublished)
                .filter(sale -> sale.price() != null && sale.price().signum() > 0)
                .orElseThrow(() -> new NotFoundException(FinancingErrorCodes.CREDIT_LISTING_NOT_AVAILABLE,
                        "The listing is not available"));
    }

    CreditApplication ownBankApplication(UUID applicationId) {
        UUID bankId = catalogService.myBankId();
        CreditApplication application = applicationRepository.findById(applicationId);
        if (application == null || !application.getBankId().equals(bankId)) {
            throw new NotFoundException(FinancingErrorCodes.CREDIT_APPLICATION_NOT_FOUND, "Request not found");
        }
        return application;
    }

    BankApplicationView bankView(CreditApplication a) {
        BigDecimal free = a.getMonthlyIncome().subtract(a.getMonthlyExpenses()).subtract(a.getMonthlyDebtPayments())
                .subtract(a.getMonthlyPayment()).multiply(BigDecimal.valueOf(100))
                .divide(a.getMonthlyIncome(), 2, RoundingMode.HALF_UP);
        BuyerContact contact = userContactPort.findContact(a.getBuyerId())
                .map(c -> new BuyerContact(c.fullName(), c.email(), c.phone()))
                .orElse(null);
        return new BankApplicationView(view(a, banks(), leadQualifier.priorContactDays(a.getBankId())),
                a.getMonthlyIncome(), a.getMonthlyExpenses(),
                a.getMonthlyDebtPayments(), a.getEmploymentType(), a.getEmploymentMonths(), a.getIdentityRank(),
                free, contact);
    }

    /** What the buyer sees: no qualification, no remuneration. */
    private ApplicationView view(CreditApplication application, Map<UUID, Bank> banks) {
        LoanProduct product = productRepository.findById(application.getProductId());
        return FinancingViewMapper.application(application, nameOf(banks.get(application.getBankId())),
                product == null ? null : product.getName());
    }

    /** What the bank sees: with the qualification and its acceptance (D9, D11). */
    private ApplicationView view(CreditApplication application, Map<UUID, Bank> banks, int priorContactDays) {
        LoanProduct product = productRepository.findById(application.getProductId());
        return FinancingViewMapper.application(application, nameOf(banks.get(application.getBankId())),
                product == null ? null : product.getName(), FinancingViewMapper.lead(application, priorContactDays));
    }

    private Map<UUID, Bank> banks() {
        return bankRepository.all().stream().collect(Collectors.toMap(Bank::getId, Function.identity()));
    }

    private static String nameOf(Bank bank) {
        return bank == null ? null : bank.getName();
    }

    static String title(ListingSaleSnapshot listing) {
        String text = listing.brand() != null
                ? (listing.brand() + " " + (listing.model() == null ? "" : listing.model()) + " "
                + (listing.modelYear() == null ? "" : listing.modelYear())).trim()
                : listing.title();
        if (text == null || text.isBlank()) {
            text = "Vehículo";
        }
        return text.length() > 200 ? text.substring(0, 200) : text;
    }

    static String money(BigDecimal amount, String currency) {
        NumberFormat format = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-CR"));
        return ("USD".equals(currency) ? "$" : "₡") + format.format(amount);
    }
}
