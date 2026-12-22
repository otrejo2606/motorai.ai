package ai.motoria.financing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.common.port.UserLookupPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.domain.BankOperator;
import ai.motoria.financing.domain.LoanProduct;
import ai.motoria.financing.dto.FinancingViews.BankRequest;
import ai.motoria.financing.dto.FinancingViews.BankView;
import ai.motoria.financing.dto.FinancingViews.OperatorRequest;
import ai.motoria.financing.dto.FinancingViews.OperatorView;
import ai.motoria.financing.dto.FinancingViews.ProductRequest;
import ai.motoria.financing.dto.FinancingViews.ProductView;
import ai.motoria.financing.exception.FinancingErrorCodes;
import ai.motoria.financing.repository.BankOperatorRepository;
import ai.motoria.financing.repository.BankRepository;
import ai.motoria.financing.repository.LoanProductRepository;
import ai.motoria.common.audit.Audited;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Banks and their credit lines (add-estudio-crediticio D1, D2). ADMIN registers banks and their operators; ADMIN or the
 * bank's own operators load and change the conditions of its products.
 */
@ApplicationScoped
public class BankCatalogService {

    @Inject
    BankRepository bankRepository;

    @Inject
    BankOperatorRepository operatorRepository;

    @Inject
    LoanProductRepository productRepository;

    @Inject
    UserLookupPort userLookupPort;

    @Inject
    UserContactPort userContactPort;

    @Inject
    CurrentUser currentUser;

    // ---------- public ----------

    @Transactional
    public List<ProductView> offeredProducts() {
        Map<UUID, Bank> banks = bankRepository.all().stream().collect(Collectors.toMap(Bank::getId, Function.identity()));
        return productRepository.offered().stream()
                .map(product -> FinancingViewMapper.product(product, banks.get(product.getBankId())))
                .toList();
    }

    // ---------- ADMIN ----------

    @Transactional
    public List<BankView> list() {
        return bankRepository.all().stream().map(this::view).toList();
    }

    @Transactional
    @Audited
    public BankView create(BankRequest request) {
        String name = request.name().trim();
        if (bankRepository.nameTaken(name, null)) {
            throw new BusinessRuleException(FinancingErrorCodes.BANK_NAME_TAKEN, "A bank with that name exists");
        }
        Bank bank = Bank.register(name, FinancingViewMapper.blankToNull(request.contactEmail()),
                FinancingViewMapper.blankToNull(request.website()));
        bankRepository.persist(bank);
        return view(bank);
    }

    @Transactional
    @Audited
    public BankView update(UUID bankId, BankRequest request) {
        Bank bank = bank(bankId);
        String name = request.name().trim();
        if (bankRepository.nameTaken(name, bankId)) {
            throw new BusinessRuleException(FinancingErrorCodes.BANK_NAME_TAKEN, "A bank with that name exists");
        }
        bank.update(name, FinancingViewMapper.blankToNull(request.contactEmail()),
                FinancingViewMapper.blankToNull(request.website()), request.active() == null || request.active());
        return view(bank);
    }

    @Transactional
    @Audited
    public BankView addOperator(UUID bankId, OperatorRequest request) {
        Bank bank = bank(bankId);
        UUID userId = userLookupPort.findUserIdByEmail(request.email())
                .orElseThrow(() -> new BusinessRuleException(FinancingErrorCodes.BANK_OPERATOR_UNKNOWN_USER,
                        "No profile with that e-mail; the person must sign in to Motoria once"));
        operatorRepository.bankOf(userId).ifPresent(current -> {
            if (!current.equals(bankId)) {
                throw new BusinessRuleException(FinancingErrorCodes.BANK_OPERATOR_OTHER_BANK,
                        "The person already answers for another bank");
            }
        });
        if (operatorRepository.findByIdOptional(new BankOperator.Key(bankId, userId)).isEmpty()) {
            operatorRepository.persist(new BankOperator(bankId, userId, Instant.now()));
        }
        return view(bank);
    }

    @Transactional
    @Audited
    public BankView removeOperator(UUID bankId, UUID userId) {
        Bank bank = bank(bankId);
        operatorRepository.deleteById(new BankOperator.Key(bankId, userId));
        return view(bank);
    }

    @Transactional
    @Audited
    public ProductView addProduct(UUID bankId, ProductRequest request) {
        Bank bank = bank(bankId);
        LoanProduct product = LoanProduct.create(bankId, FinancingViewMapper.terms(request));
        productRepository.persist(product);
        return FinancingViewMapper.product(product, bank);
    }

    @Transactional
    @Audited
    public ProductView updateProduct(UUID productId, ProductRequest request) {
        LoanProduct product = product(productId);
        product.update(FinancingViewMapper.terms(request));
        return FinancingViewMapper.product(product, bankRepository.findById(product.getBankId()));
    }

    // ---------- bank operators ----------

    /** The bank the signed-in operator answers for. */
    @Transactional
    public UUID myBankId() {
        UUID bankId = operatorRepository.bankOf(currentUser.id())
                .orElseThrow(() -> new ForbiddenOperationException(FinancingErrorCodes.NOT_BANK_OPERATOR,
                        "The signed-in person does not answer for any bank"));
        // A deactivated bank keeps its operators linked (to reactivate it later) but they lose the portal.
        boolean active = bankRepository.findByIdOptional(bankId).map(Bank::isActive).orElse(false);
        if (!active) {
            throw new ForbiddenOperationException(FinancingErrorCodes.BANK_INACTIVE, "The bank is not active");
        }
        return bankId;
    }

    @Transactional
    public BankView myBank() {
        return view(bank(myBankId()));
    }

    @Transactional
    @Audited
    public ProductView addMyProduct(ProductRequest request) {
        return addProduct(myBankId(), request);
    }

    @Transactional
    @Audited
    public ProductView updateMyProduct(UUID productId, ProductRequest request) {
        LoanProduct product = product(productId);
        if (!product.getBankId().equals(myBankId())) {
            // Never reveal another bank's product.
            throw new NotFoundException(FinancingErrorCodes.LOAN_PRODUCT_NOT_FOUND, "Product not found");
        }
        return updateProduct(productId, request);
    }

    // ---------- internals ----------

    Bank bank(UUID bankId) {
        Bank bank = bankRepository.findById(bankId);
        if (bank == null) {
            throw new NotFoundException(FinancingErrorCodes.BANK_NOT_FOUND, "Bank not found");
        }
        return bank;
    }

    LoanProduct product(UUID productId) {
        LoanProduct product = productRepository.findById(productId);
        if (product == null) {
            throw new NotFoundException(FinancingErrorCodes.LOAN_PRODUCT_NOT_FOUND, "Product not found");
        }
        return product;
    }

    private BankView view(Bank bank) {
        List<ProductView> products = productRepository.forBank(bank.getId()).stream()
                .map(product -> FinancingViewMapper.product(product, bank)).toList();
        List<OperatorView> operators = operatorRepository.forBank(bank.getId()).stream()
                .map(operator -> new OperatorView(operator.getUserId(),
                        userContactPort.findContact(operator.getUserId()).map(UserContactSnapshot::email).orElse(null),
                        operator.getCreatedAt()))
                .toList();
        return new BankView(bank.getId(), bank.getName(), bank.getContactEmail(), bank.getWebsite(), bank.isActive(),
                products, operators);
    }
}
