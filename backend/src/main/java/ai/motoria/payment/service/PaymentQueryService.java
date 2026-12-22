package ai.motoria.payment.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.Roles;
import ai.motoria.payment.domain.Charge;
import ai.motoria.payment.domain.ChargeStatus;
import ai.motoria.payment.dto.ChargeResponse;
import ai.motoria.payment.exception.PaymentErrorCodes;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.repository.ChargeRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.UUID;

/** Reading charges: the payer sees their own, the backoffice sees all (least privilege, ISO 27001 A.5.15). */
@ApplicationScoped
public class PaymentQueryService {

    @Inject
    ChargeService chargeService;

    @Inject
    ChargeRepository chargeRepository;

    @Inject
    CurrentUser currentUser;

    @Inject
    PaymentGateways gateways;

    @Transactional
    public ChargeResponse get(UUID chargeId) {
        return response(own(chargeId));
    }

    /** The charge with the simulated flag of its provider (sandbox or OmniaBrain simulator). */
    public ChargeResponse response(Charge charge) {
        java.util.Optional<PaymentGateway> gateway = gateways.find(charge.getProvider());
        return ChargeResponse.of(charge, gateway.map(PaymentGateway::simulated).orElse(false),
                gateway.map(PaymentGateway::usesHostedForm).orElse(false));
    }

    /** «Mis pagos»: the caller's own charges, newest first, with the link to each electronic invoice. */
    @Transactional
    public PageResponse<ChargeResponse> mine(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        PanacheQuery<Charge> query = chargeRepository.pageForPayer(currentUser.id(), safePage, safeSize);
        return new PageResponse<>(query.list().stream().map(this::response).toList(), safePage, safeSize,
                query.count());
    }

    /** The charge if the caller is its payer or works in the backoffice. */
    @Transactional
    public Charge own(UUID chargeId) {
        Charge charge = chargeService.get(chargeId);
        if (!charge.getPayerId().equals(currentUser.id()) && !currentUser.isBackoffice()
                && !currentUser.hasRole(Roles.ADMIN)) {
            // Same answer as a missing charge would leak less, but the id is a random UUID the caller already holds.
            throw new ForbiddenOperationException(PaymentErrorCodes.PAYMENT_ACCESS_DENIED, "Access denied to charge");
        }
        return charge;
    }

    @Transactional
    public PageResponse<ChargeResponse> list(ChargeStatus status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        PanacheQuery<Charge> query = chargeRepository.page(status, safePage, safeSize);
        return new PageResponse<>(query.list().stream().map(this::response).toList(), safePage, safeSize, query.count());
    }
}
