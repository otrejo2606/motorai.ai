package ai.motoria.coverage.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.coverage.domain.ClaimCase;
import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.ClaimSla;
import ai.motoria.coverage.domain.ClaimStatus;
import ai.motoria.coverage.domain.Contract;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.dto.CoverageRequests;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.exception.CoverageErrorCodes;
import ai.motoria.coverage.integration.OperationsDeskPort;
import ai.motoria.coverage.repository.ClaimCaseRepository;
import ai.motoria.coverage.repository.ContractRepository;
import ai.motoria.coverage.repository.CoverageEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-respaldo-aliados D4: report on an active warranty, the desk seam, one review and the overdue job. */
class ClaimServiceTest {

    private final ClaimCaseRepository claims = mock(ClaimCaseRepository.class);
    private final ContractRepository contracts = mock(ContractRepository.class);
    private final CoverageNotifier notifier = mock(CoverageNotifier.class);
    private final OperationsDeskPort desk = mock(OperationsDeskPort.class);
    private final UUID buyer = UUID.randomUUID();
    private ClaimService service;
    private Contract contract;

    @BeforeEach
    void setUp() {
        service = new ClaimService();
        service.claims = claims;
        service.contracts = contracts;
        service.eventRepository = mock(CoverageEventRepository.class);
        CoverageTimeline timeline = new CoverageTimeline();
        timeline.repository = service.eventRepository;
        service.timeline = timeline;
        service.notifier = notifier;
        service.operationsDesk = desk;
        service.userContactPort = mock(UserContactPort.class);
        service.mediaPort = mock(MediaPort.class);
        CoverageSettings settings = new CoverageSettings();
        settings.slaReported = Duration.ofHours(1);
        settings.slaInReview = Duration.ofHours(4);
        settings.slaDiagnosis = Duration.ofHours(48);
        settings.slaQuoted = Duration.ofHours(24);
        service.settings = settings;
        Instant start = Instant.now().minus(Duration.ofDays(60));
        contract = Contract.issue(CoverageProduct.WARRANTY, null, UUID.randomUUID(), buyer, null, "COL-1", start,
                start.plus(Duration.ofDays(90)), "WhatsApp", new Contract.Terms(3,
                        EnumSet.copyOf(ClaimComponent.POWERTRAIN), null, null, "USD", 30, 0, null, null));
        contract.describeVehicle(UUID.randomUUID(), "Toyota RAV4", "TRANSMISSION:TRANSMISSION_SHIFTING");
        when(contracts.findByIdOptional(contract.getId())).thenReturn(Optional.of(contract));
        when(claims.findByCode(anyString())).thenReturn(Optional.empty());
    }

    private CoverageRequests.ReportClaim report(ClaimComponent component) {
        return new CoverageRequests.ReportClaim(contract.getId(), component, "Golpeteo en la caja al cambiar", 90000,
                null);
    }

    @Test
    void reportsOnTheBuyersActiveWarrantyAndOpensTheDeskTicket() {
        CoverageViews.ClaimView view = service.report(buyer, report(ClaimComponent.TRANSMISSION));
        assertTrue(view.code().startsWith("MOT-A-"));
        assertEquals(ClaimStatus.REPORTED, view.status());
        assertTrue(view.preexisting(), "the sale inspection recorded a transmission failure");
        verify(desk).claimOpened(any());
        verify(notifier).notify(eq(buyer), anyString(), anyString());
        assertThrows(NotFoundException.class, () -> service.report(UUID.randomUUID(), report(ClaimComponent.ENGINE)),
                "another person's warranty answers not found");
        contract.cancel();
        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.report(buyer, report(ClaimComponent.ENGINE)));
        assertEquals(CoverageErrorCodes.COVERAGE_NO_ACTIVE_WARRANTY, error.getCode());
    }

    @Test
    void theBuyerAsksForOneReviewOfARejection() {
        ClaimCase claim = ClaimCase.report("MOT-A-AB2C3", contract, buyer, ClaimComponent.ENGINE,
                "Golpeteo en el motor al arrancar", 90000, List.of(), Instant.now(), ClaimSla.defaults());
        claim.move(ClaimStatus.REJECTED, new ClaimCase.Decision("Mantenimiento omitido", "Cláusula 4", null, null, null,
                null), Instant.now(), ClaimSla.defaults());
        when(claims.findForUpdate(claim.getId())).thenReturn(Optional.of(claim));
        assertThrows(NotFoundException.class, () -> service.requestReview(UUID.randomUUID(), claim.getId()));
        CoverageViews.ClaimView view = service.requestReview(buyer, claim.getId());
        assertEquals(ClaimStatus.IN_REVIEW, view.status());
        claim.move(ClaimStatus.REJECTED, new ClaimCase.Decision("Se mantiene", "Cláusula 4", null, null, null, null),
                Instant.now(), ClaimSla.defaults());
        BusinessRuleException again = assertThrows(BusinessRuleException.class,
                () -> service.requestReview(buyer, claim.getId()));
        assertEquals(CoverageErrorCodes.COVERAGE_REVIEW_NOT_AVAILABLE, again.getCode());
    }

    @Test
    void theOverdueJobEscalatesOnceAndTellsTheBuyer() {
        Instant reported = Instant.now().minus(Duration.ofHours(3));
        ClaimCase claim = ClaimCase.report("MOT-A-AB2C3", contract, buyer, ClaimComponent.ENGINE,
                "Golpeteo en el motor al arrancar", 90000, List.of(), reported, ClaimSla.defaults());
        when(claims.lateCandidates(any(), anyInt())).thenReturn(List.of(claim));
        assertEquals(1, service.flagOverdue(Instant.now(), 50));
        assertTrue(claim.isOverdue());
        assertEquals(0, service.flagOverdue(Instant.now(), 50));
        verify(notifier, times(1)).notify(eq(buyer), anyString(), anyString());
    }
}
