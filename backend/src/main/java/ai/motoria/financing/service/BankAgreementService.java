package ai.motoria.financing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.financing.domain.Bank;
import ai.motoria.financing.domain.BankAgreement;
import ai.motoria.financing.dto.RemunerationViews.AgreementDefaults;
import ai.motoria.financing.dto.RemunerationViews.AgreementRequest;
import ai.motoria.financing.dto.RemunerationViews.AgreementView;
import ai.motoria.financing.exception.FinancingErrorCodes;
import ai.motoria.financing.repository.BankAgreementRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * The remuneration agreement of each bank (add-estudio-crediticio D12): ADMIN signs it in the backoffice, the bank sees
 * its own in its portal. One per bank and one mode active; changing it applies to what is accrued from then on.
 */
@ApplicationScoped
public class BankAgreementService {

    @Inject
    BankAgreementRepository agreements;

    @Inject
    BankCatalogService catalogService;

    @Inject
    FinancingSettings settings;

    @Inject
    ExchangeRate exchangeRate;

    public AgreementDefaults defaults() {
        return new AgreementDefaults(settings.requestFeeOpening(), settings.requestFeeTarget(),
                settings.requestFeeFloor(), settings.disbursementPct(), settings.leasingPct(), settings.minFee(),
                settings.maxFee(), settings.attributionDays(), settings.priorContactDays(),
                exchangeRate.colonesPerDollar());
    }

    @Transactional
    public AgreementView of(UUID bankId) {
        Bank bank = catalogService.bank(bankId);
        return agreements.forBank(bankId).map(agreement -> view(agreement, bank))
                .orElseThrow(() -> new NotFoundException(FinancingErrorCodes.BANK_AGREEMENT_NOT_FOUND,
                        "The bank has no remuneration agreement yet"));
    }

    @Transactional
    public AgreementView mine() {
        return of(catalogService.myBankId());
    }

    @Transactional
    @Audited
    public AgreementView save(UUID bankId, AgreementRequest request) {
        Bank bank = catalogService.bank(bankId);
        BankAgreement.Terms terms = new BankAgreement.Terms(request.mode(), request.requestFee(),
                request.disbursementPct(), request.leasingPct(), request.minFee(), request.maxFee(),
                request.attributionDays() == null ? settings.attributionDays() : request.attributionDays(),
                request.priorContactDays() == null ? settings.priorContactDays() : request.priorContactDays(),
                request.validFrom(), request.validUntil(), request.signedAt(),
                request.active() == null || request.active(), request.reference(), request.notes());
        BankAgreement agreement;
        try {
            agreement = agreements.forBank(bankId).orElse(null);
            if (agreement == null) {
                agreement = BankAgreement.create(bankId, terms, settings.requestFeeFloor());
                agreements.persist(agreement);
            } else {
                agreement.update(terms, settings.requestFeeFloor());
            }
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(FinancingErrorCodes.BANK_AGREEMENT_INVALID, exception.getMessage());
        }
        return view(agreement, bank);
    }

    static AgreementView view(BankAgreement a, Bank bank) {
        return new AgreementView(a.getId(), a.getBankId(), bank == null ? null : bank.getName(), a.getMode(),
                a.getRequestFee(), a.getDisbursementPct(), a.getLeasingPct(), a.getMinFee(), a.getMaxFee(),
                a.getAttributionDays(), a.getPriorContactDays(), a.getValidFrom(), a.getValidUntil(), a.getSignedAt(),
                a.isActive(), a.getReference(), a.getNotes(), a.payableAt(Instant.now()));
    }
}
