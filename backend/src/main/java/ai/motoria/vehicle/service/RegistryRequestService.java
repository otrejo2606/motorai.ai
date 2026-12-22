package ai.motoria.vehicle.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.vehicle.domain.RegistryRequest;
import ai.motoria.vehicle.domain.RegistryRequestStatus;
import ai.motoria.vehicle.domain.Vehicle;
import ai.motoria.vehicle.dto.RegistryRequestResponse;
import ai.motoria.vehicle.exception.VehicleErrorCodes;
import ai.motoria.vehicle.mapper.VehicleMapper;
import ai.motoria.vehicle.repository.RegistryRequestRepository;
import ai.motoria.vehicle.repository.VehicleRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * "Que Motoria lo obtenga" (design D1 step 3): the seller accepts the configured fee, a task appears in the
 * backoffice, and the vehicle stays in REGISTRY_PENDING until the operator uploads the report.
 * add-cobros-motoria: the request waits in AWAITING_PAYMENT until its charge is paid, so the operator never buys a
 * report that was not paid; without a payment provider the option is not offered.
 */
@ApplicationScoped
public class RegistryRequestService {

    @Inject
    RegistryRequestRepository registryRequestRepository;

    @Inject
    VehicleRepository vehicleRepository;

    @Inject
    VehicleService vehicleService;

    @Inject
    VehicleRegistrySettings settings;

    @Inject
    VehicleMapper vehicleMapper;

    @Inject
    CurrentUser currentUser;

    @Inject
    ChargePort chargePort;

    @Audited
    @Transactional
    public RegistryRequestResponse create(UUID vehicleId, BigDecimal acceptedFee) {
        BigDecimal fee = settings.registryRequestFee()
                .orElseThrow(() -> new BusinessRuleException(VehicleErrorCodes.REGISTRY_REQUEST_NOT_AVAILABLE,
                        "This option is not available yet"));
        if (acceptedFee.compareTo(fee) != 0) {
            throw new BusinessRuleException(VehicleErrorCodes.REGISTRY_REQUEST_FEE_MISMATCH,
                    "The accepted fee does not match the current fee");
        }
        Vehicle vehicle = vehicleService.findAccessible(vehicleId);
        if (registryRequestRepository.existsOpen(vehicleId)) {
            throw new InvalidStateException(VehicleErrorCodes.REGISTRY_REQUEST_ALREADY_OPEN, "A request is already open");
        }
        vehicleService.requireNoReviewOfOthers(vehicle, currentUser.id());
        try {
            vehicle.awaitRegistryRequest();
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(VehicleErrorCodes.VEHICLE_INVALID_STATE,
                    "The vehicle already has a registry document");
        }
        if (!chargePort.available()) {
            throw new BusinessRuleException(VehicleErrorCodes.REGISTRY_REQUEST_NOT_AVAILABLE,
                    "This option is not available until online payment is enabled");
        }
        RegistryRequest request = RegistryRequest.openAwaitingPayment(vehicleId, currentUser.id(), fee,
                settings.registryRequestCurrency());
        try {
            registryRequestRepository.persistAndFlush(request);
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(VehicleErrorCodes.REGISTRY_REQUEST_ALREADY_OPEN, "A request is already open");
            }
            throw exception;
        }
        ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.REGISTRY_REQUEST, request.getId(),
                request.getRequestedBy(), fee, settings.registryRequestCurrency(), "Informe registral " + vehicle.getPlate()));
        request.attachCharge(charge.id());
        return vehicleMapper.toResponse(request, vehicle).withCheckout(charge.checkoutUrl());
    }

    public PageResponse<RegistryRequestResponse> list(RegistryRequestStatus status, int page, int size) {
        RegistryRequestStatus effective = status == null ? RegistryRequestStatus.PENDING : status;
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<RegistryRequestResponse> items = registryRequestRepository.pageByStatus(effective, safePage, safeSize).stream()
                .map(request -> vehicleMapper.toResponse(request,
                        vehicleRepository.findByIdOptional(request.getVehicleId()).orElse(null)))
                .toList();
        return new PageResponse<>(items, safePage, safeSize, registryRequestRepository.countByStatus(effective));
    }

    /**
     * The operator uploaded the registry PDF (media owned by the operator); the vehicle goes to REGISTRY_IN_REVIEW.
     */
    @Audited
    @Transactional
    public RegistryRequestResponse fulfill(UUID requestId, UUID mediaId) {
        UUID operatorId = currentUser.id();
        RegistryRequest request = registryRequestRepository.findByIdOptional(requestId)
                .orElseThrow(() -> new NotFoundException(VehicleErrorCodes.REGISTRY_REQUEST_NOT_FOUND, "Request not found"));
        if (request.getStatus() != RegistryRequestStatus.PENDING) {
            throw new InvalidStateException(VehicleErrorCodes.REGISTRY_REQUEST_INVALID_STATE, "The request is not pending");
        }
        vehicleService.requireRegistryDocument(mediaId, operatorId);
        Vehicle vehicle = vehicleService.findVehicle(request.getVehicleId());
        vehicleService.attach(vehicle, mediaId, request.getRequestedBy());
        request.fulfill(mediaId, operatorId.toString(), Instant.now());
        return vehicleMapper.toResponse(request, vehicle);
    }
}
