package ai.motoria.partner.service;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.partner.domain.Appointment;
import ai.motoria.partner.domain.Partner;
import ai.motoria.partner.domain.PartnerOperator;
import ai.motoria.partner.dto.PartnerAppointmentResponse;
import ai.motoria.partner.dto.PartnerResponse;
import ai.motoria.partner.exception.PartnerErrorCodes;
import ai.motoria.partner.mapper.PartnerMapper;
import ai.motoria.partner.repository.AppointmentRepository;
import ai.motoria.partner.repository.PartnerOperatorRepository;
import ai.motoria.partner.repository.PartnerRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What the partner operator sees: their partners and the appointments of a day. Transitions go through the
 * inspection module (F2 design D10).
 */
@ApplicationScoped
public class PartnerPortalService {

    @Inject
    PartnerOperatorRepository partnerOperatorRepository;

    @Inject
    PartnerRepository partnerRepository;

    @Inject
    AppointmentRepository appointmentRepository;

    @Inject
    PartnerMapper partnerMapper;

    @Inject
    PartnerSettings settings;

    @Inject
    CurrentUser currentUser;

    @Inject
    VehicleRegistryPort vehicleRegistryPort;

    @Transactional
    public List<PartnerResponse> myPartners() {
        return partnersOf(currentUser.id()).values().stream().map(partnerMapper::toResponse).toList();
    }

    @Transactional
    public PageResponse<PartnerAppointmentResponse> appointments(LocalDate date, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Map<UUID, Partner> partners = partnersOf(currentUser.id());
        if (partners.isEmpty()) {
            throw new ForbiddenOperationException(PartnerErrorCodes.PARTNER_OPERATOR_NOT_ALLOWED,
                    "The user is not an active operator of any partner");
        }
        ZoneId zone = settings.zone();
        LocalDate day = date == null ? LocalDate.now(zone) : date;
        Instant from = day.atStartOfDay(zone).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(zone).toInstant();
        PanacheQuery<Appointment> query = appointmentRepository.findByPartnersBetween(List.copyOf(partners.keySet()), from,
                to, safePage, safeSize);
        List<PartnerAppointmentResponse> items = query.list().stream()
                .map(appointment -> partnerMapper.toResponse(appointment,
                        partners.get(appointment.getPartnerId()).getLegalName(),
                        vehicleRegistryPort.findVehicle(appointment.getVehicleId())))
                .toList();
        return new PageResponse<>(items, safePage, safeSize, query.count());
    }

    private Map<UUID, Partner> partnersOf(UUID userId) {
        List<UUID> partnerIds = partnerOperatorRepository.listActiveByUser(userId).stream()
                .map(PartnerOperator::getPartnerId)
                .toList();
        return partnerIds.stream()
                .map(partnerRepository::findByIdOptional)
                .flatMap(java.util.Optional::stream)
                .collect(Collectors.toMap(Partner::getId, Function.identity(), (first, second) -> first));
    }
}
