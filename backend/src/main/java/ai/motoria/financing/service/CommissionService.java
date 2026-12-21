package ai.motoria.financing.service;

import ai.motoria.financing.domain.BankAgreement;
import ai.motoria.financing.domain.CommissionCalculator;
import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.domain.CreditCommission;
import ai.motoria.financing.domain.LeadStatus;
import ai.motoria.financing.repository.BankAgreementRepository;
import ai.motoria.financing.repository.CreditCommissionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/**
 * Accrues what a bank owes for a request (add-estudio-crediticio D12): the fee per request when it accepts a qualified
 * request, or the percentage of the disbursement when it formalizes, inside the attribution window and with its
 * agreement payable at that moment. Amounts in USD: a loan in colones is converted with the configured reference rate
 * ({@code MOTORIA_FINANCING_USD_CRC_RATE}), which is stored with the line.
 */
@ApplicationScoped
public class CommissionService {

    @Inject
    BankAgreementRepository agreements;

    @Inject
    CreditCommissionRepository commissions;

    @Inject
    ExchangeRate exchangeRate;

    /** The bank accepted the qualified request (or formalized it while it was pending). */
    public Optional<CreditCommission> onAccept(CreditApplication application, Instant now) {
        if (!application.isQualified() || application.getLeadStatus() != LeadStatus.ACCEPTED
                || !application.withinWindow(now)) {
            return Optional.empty();
        }
        Optional<BankAgreement> agreement = payable(application, now);
        if (agreement.isEmpty()) {
            return Optional.empty();
        }
        return CommissionCalculator.onAccept(agreement.get().calculatorTerms())
                .filter(accrual -> !commissions.exists(application.getId(), accrual.kind()))
                .map(accrual -> persist(CreditCommission.accrue(application, agreement.get(), accrual, null, now)));
    }

    /** The bank formalized: the date it reports must be inside the window. */
    public Optional<CreditCommission> onFormalize(CreditApplication application, Instant now) {
        if (!application.isQualified() || application.getLeadStatus() != LeadStatus.ACCEPTED
                || application.getFormalizedOn() == null || application.getAttributionUntil() == null
                || application.getFormalizedOn().isAfter(
                application.getAttributionUntil().atZone(BankAgreement.ZONE).toLocalDate())) {
            return Optional.empty();
        }
        Optional<BankAgreement> agreement = payable(application, now);
        if (agreement.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal amount = application.getDisbursedAmount();
        String currency = application.getCurrency();
        BigDecimal usd = exchangeRate.convert(amount, currency, "USD");
        CreditCommission.Base base = new CreditCommission.Base(amount, currency, usd,
                "USD".equals(currency) ? null : exchangeRate.colonesPerDollar());
        BigDecimal advance = commissions.accruedFor(application.getId());
        return CommissionCalculator.onFormalize(agreement.get().calculatorTerms(), application.getProductKind(), usd,
                        advance)
                .filter(accrual -> !commissions.exists(application.getId(), accrual.kind()))
                .map(accrual -> persist(CreditCommission.accrue(application, agreement.get(), accrual, base, now)));
    }

    private Optional<BankAgreement> payable(CreditApplication application, Instant now) {
        return agreements.forBank(application.getBankId()).filter(value -> value.payableAt(now));
    }

    private CreditCommission persist(CreditCommission commission) {
        commissions.persist(commission);
        return commission;
    }
}
