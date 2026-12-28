package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.CarServiceTestData;
import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.domain.ServiceStatus;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.carservice.repository.CarServiceRepository;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.PartnerAgendaPort;
import ai.motoria.common.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-servicios-carro: an approved partner publishes the services its kind allows; nobody touches another's. */
class PartnerServicesServiceTest {

    private final PartnerServicesService service = new PartnerServicesService();
    private final UUID operator = UUID.randomUUID();
    private final PartnerAgendaPort.PartnerCard detailer = new PartnerAgendaPort.PartnerCard(UUID.randomUUID(),
            "Lustre Norte", "DETAILING", "HEREDIA", "Heredia", BigDecimal.ONE, BigDecimal.ONE, true);
    private final PartnerAgendaPort.PartnerCard pending = new PartnerAgendaPort.PartnerCard(UUID.randomUUID(),
            "Nuevo", "WRAP", "SAN_JOSE", "San José", BigDecimal.ONE, BigDecimal.ONE, false);

    @BeforeEach
    void setUp() {
        service.services = mock(CarServiceRepository.class);
        service.agenda = mock(PartnerAgendaPort.class);
        service.directory = mock(ServiceDirectory.class);
        service.currentUser = mock(CurrentUser.class);
        when(service.currentUser.id()).thenReturn(operator);
        when(service.agenda.partnersOfOperator(operator)).thenReturn(List.of(detailer.id(), pending.id()));
        when(service.agenda.find(detailer.id())).thenReturn(Optional.of(detailer));
        when(service.agenda.find(pending.id())).thenReturn(Optional.of(pending));
    }

    @Test
    void aDetailerPublishesDetailing() {
        service.create(save(detailer.id(), ServiceCategory.DETAILING));
        verify(service.services).persist(any(CarService.class));
    }

    @Test
    void aDetailerCannotPublishBodyAndPaint() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.create(
                save(detailer.id(), ServiceCategory.BODY_PAINT)));
        assertEquals(CarServiceErrorCodes.SERVICES_CATEGORY_NOT_ALLOWED, error.getCode());
    }

    @Test
    void aPartnerNotYetApprovedPublishesNothing() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.create(
                save(pending.id(), ServiceCategory.WRAP)));
        assertEquals(CarServiceErrorCodes.SERVICES_PARTNER_NOT_ACTIVE, error.getCode());
        verify(service.services, never()).persist(any(CarService.class));
    }

    @Test
    void anotherPartnerIsForbiddenAndItsServicesNotFound() {
        UUID other = UUID.randomUUID();
        assertThrows(ForbiddenOperationException.class, () -> service.create(save(other,
                ServiceCategory.DETAILING)));
        CarService foreign = CarServiceTestData.detailing(other);
        when(service.services.findById(foreign.getId())).thenReturn(foreign);
        assertThrows(NotFoundException.class, () -> service.setActive(foreign.getId(), false));
        assertThrows(NotFoundException.class, () -> service.update(foreign.getId(), save(other,
                ServiceCategory.DETAILING)));
        assertEquals(ServiceStatus.ACTIVE, foreign.getStatus());
    }

    private static ServiceRequests.SaveService save(UUID partnerId, ServiceCategory category) {
        return new ServiceRequests.SaveService(partnerId, category, "Detailing completo", null,
                List.of("Lavado"), null, 180, CarServiceTestData.prices(35000, 40000, 48000, 55000, 62000), false,
                null, List.of(), List.of(), List.of(), 10, null);
    }
}
