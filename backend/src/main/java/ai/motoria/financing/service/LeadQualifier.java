package ai.motoria.financing.service;

import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.financing.domain.BankAgreement;
import ai.motoria.financing.domain.CreditApplication;
import ai.motoria.financing.domain.LoanProduct;
import ai.motoria.financing.domain.MotCode;
import ai.motoria.financing.domain.Qualification;
import ai.motoria.financing.domain.QualificationReason;
import ai.motoria.financing.repository.BankAgreementRepository;
import ai.motoria.financing.repository.CreditApplicationRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Decides, when a request is sent, whether it is a qualified lead and why not (add-estudio-crediticio D9), gives it its
 * MOT code and its attribution window (the bank's agreement, or the configured default).
 */
@ApplicationScoped
public class LeadQualifier {

    @Inject
    CreditApplicationRepository applications;

    @Inject
    BankAgreementRepository agreements;

    @Inject
    UserContactPort userContactPort;

    @Inject
    FinancingSettings settings;

    /** Call before persisting the new request. */
    public List<QualificationReason> qualify(CreditApplication application, LoanProduct product, int identityRank,
                                             boolean bankConsent, Instant now) {
        int windowDays = windowDays(application.getBankId());
        boolean duplicate = applications.sentSince(application.getBuyerId(), application.getListingId(),
                application.getBankId(), now.minus(Duration.ofDays(windowDays)));
        String phone = userContactPort.findContact(application.getBuyerId()).map(UserContactSnapshot::phone)
                .orElse(null);
        List<QualificationReason> reasons = Qualification.evaluate(new Qualification.Facts(application.getListingId(),
                application.getLoanAmount(), application.getDownPayment(), application.getTermMonths(), identityRank,
                bankConsent, phone, duplicate));
        application.qualify(newCode(), product.getKind(), reasons, Duration.ofDays(windowDays), now);
        return reasons;
    }

    public int windowDays(UUID bankId) {
        return agreements.forBank(bankId).map(BankAgreement::getAttributionDays).orElse(settings.attributionDays());
    }

    public int priorContactDays(UUID bankId) {
        return agreements.forBank(bankId).map(BankAgreement::getPriorContactDays).orElse(settings.priorContactDays());
    }

    private String newCode() {
        for (int attempt = 0; attempt < 8; attempt++) {
            String code = MotCode.next();
            if (!applications.codeTaken(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not find a free MOT code");
    }
}
