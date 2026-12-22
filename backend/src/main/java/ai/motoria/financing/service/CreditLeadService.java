package ai.motoria.financing.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.financing.domain.BankAgreement;
import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.domain.LeadStatus;
import ai.motoria.financing.dto.FinancingViews.BankApplicationView;
import ai.motoria.financing.dto.RemunerationViews.CancellationRequest;
import ai.motoria.financing.dto.RemunerationViews.FormalizationRequest;
import ai.motoria.financing.dto.RemunerationViews.LeadDecisionRequest;
import ai.motoria.financing.dto.RemunerationViews.PriorContactRequest;
import ai.motoria.financing.exception.FinancingErrorCodes;
import ai.motoria.financing.repository.BankRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * What the bank reports about a request as a lead (add-estudio-crediticio D11): it accepts a qualified request or
 * rejects it as not qualified with the reason, documents a prior contact within the days of its agreement, and reports
 * the formalization (amount disbursed, date, insurance included) or the cancellation. Acceptance and formalization accrue
 * the remuneration of its agreement (D12).
 */
@ApplicationScoped
public class CreditLeadService {

    @Inject
    CreditStudyService creditStudyService;

    @Inject
    CommissionService commissionService;

    @Inject
    LeadQualifier leadQualifier;

    @Inject
    BankRepository bankRepository;

    @Inject
    NotificationPort notificationPort;

    @Inject
    CurrentUser currentUser;

    @Transactional
    @Audited
    public BankApplicationView decideLead(UUID applicationId, LeadDecisionRequest request) {
        CreditApplication application = creditStudyService.ownBankApplication(applicationId);
        Instant now = Instant.now();
        try {
            if (request.decision() == LeadStatus.ACCEPTED) {
                application.acceptLead(currentUser.id(), now);
                commissionService.onAccept(application, now);
            } else if (request.decision() == LeadStatus.REJECTED) {
                application.rejectLead(request.note(), currentUser.id(), now);
            } else {
                throw new BusinessRuleException(FinancingErrorCodes.CREDIT_DECISION_INVALID,
                        "The decision must be ACCEPTED or REJECTED");
            }
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_DECISION_INVALID, exception.getMessage());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(FinancingErrorCodes.CREDIT_LEAD_INVALID_STATE, exception.getMessage());
        }
        return creditStudyService.bankView(application);
    }

    @Transactional
    @Audited
    public BankApplicationView priorContact(UUID applicationId, PriorContactRequest request) {
        CreditApplication application = creditStudyService.ownBankApplication(applicationId);
        Instant now = Instant.now();
        int days = leadQualifier.priorContactDays(application.getBankId());
        Instant deadline = application.priorContactDeadline(days);
        if (deadline != null && now.isAfter(deadline)) {
            throw new InvalidStateException(FinancingErrorCodes.CREDIT_PRIOR_CONTACT_LATE,
                    "The " + days + " days to report a prior contact are over");
        }
        try {
            application.markPriorContact(request.note(), request.evidenceUrl(), days, currentUser.id(), now);
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_DECISION_INVALID, exception.getMessage());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(FinancingErrorCodes.CREDIT_LEAD_INVALID_STATE, exception.getMessage());
        }
        return creditStudyService.bankView(application);
    }

    /** Disbursed amount the bank may report, as a percentage of the amount the buyer asked for (loanAmount). */
    @org.eclipse.microprofile.config.inject.ConfigProperty(name = "motoria.financing.formalization.min-disbursed-pct",
            defaultValue = "50")
    int minDisbursedPct = 50;

    @org.eclipse.microprofile.config.inject.ConfigProperty(name = "motoria.financing.formalization.max-disbursed-pct",
            defaultValue = "110")
    int maxDisbursedPct = 110;

    /**
     * The disbursed amount decides the commission: a figure far from the amount asked for (a typo, or inflating the
     * commission) is refused. Without a loan amount the check is not possible and the amount is refused too.
     */
    static void requireDisbursedInRange(BigDecimal loanAmount, BigDecimal disbursed, int minPct, int maxPct) {
        if (disbursed == null || loanAmount == null || loanAmount.signum() <= 0) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_FORMALIZATION_INVALID,
                    "The disbursed amount cannot be checked against the amount requested");
        }
        BigDecimal hundred = BigDecimal.valueOf(100);
        BigDecimal min = loanAmount.multiply(BigDecimal.valueOf(minPct)).divide(hundred);
        BigDecimal max = loanAmount.multiply(BigDecimal.valueOf(maxPct)).divide(hundred);
        if (disbursed.compareTo(min) < 0 || disbursed.compareTo(max) > 0) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_FORMALIZATION_INVALID,
                    "The disbursed amount must be between " + minPct + "% and " + maxPct + "% of the amount requested",
                    java.util.List.of(String.valueOf(minPct), String.valueOf(maxPct)));
        }
    }

    @Transactional
    @Audited
    public BankApplicationView formalize(UUID applicationId, FormalizationRequest request) {
        CreditApplication application = creditStudyService.ownBankApplication(applicationId);
        Instant now = Instant.now();
        LocalDate today = now.atZone(BankAgreement.ZONE).toLocalDate();
        LocalDate sent = application.getSentAt() == null ? today
                : application.getSentAt().atZone(BankAgreement.ZONE).toLocalDate();
        if (request.formalizedOn().isAfter(today) || request.formalizedOn().isBefore(sent)) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_FORMALIZATION_INVALID,
                    "The date of the formalization must be between the request and today");
        }
        requireDisbursedInRange(application.getLoanAmount(), request.disbursedAmount(), minDisbursedPct,
                maxDisbursedPct);
        boolean autoAccepted;
        try {
            autoAccepted = application.formalize(request.disbursedAmount(), request.formalizedOn(),
                    Boolean.TRUE.equals(request.includesInsurance()), currentUser.id(), now);
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(FinancingErrorCodes.CREDIT_FORMALIZATION_INVALID, exception.getMessage());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(FinancingErrorCodes.CREDIT_APPLICATION_CLOSED, exception.getMessage());
        }
        if (autoAccepted) {
            commissionService.onAccept(application, now);
        }
        commissionService.onFormalize(application, now);
        notifyBuyer(application, "Crédito formalizado: ",
                "El banco reportó su crédito como formalizado. Coordine con el banco la entrega de documentos.");
        return creditStudyService.bankView(application);
    }

    @Transactional
    @Audited
    public BankApplicationView cancel(UUID applicationId, CancellationRequest request) {
        CreditApplication application = creditStudyService.ownBankApplication(applicationId);
        try {
            application.cancel(request == null ? null : request.note(), Instant.now());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(FinancingErrorCodes.CREDIT_APPLICATION_CLOSED, exception.getMessage());
        }
        notifyBuyer(application, "Solicitud cancelada: ",
                "El banco reportó que este crédito no se formalizará. Puede probar con otro banco.");
        return creditStudyService.bankView(application);
    }

    private void notifyBuyer(CreditApplication application, String title, String body) {
        String bankName = bankRepository.findByIdOptional(application.getBankId()).map(bank -> bank.getName())
                .orElse("El banco");
        notificationPort.notify(application.getBuyerId(), NotificationType.CREDIT_DECISION,
                title + application.getVehicleTitle(), bankName + ". " + body, "/credit/applications");
    }
}
