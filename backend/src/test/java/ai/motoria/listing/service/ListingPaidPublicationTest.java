package ai.motoria.listing.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.common.port.VehicleAttributeSnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleRegistryPort.RegistryCheckAnswer;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.RegistryCheckStatus;
import ai.motoria.listing.domain.TrustLevel;
import ai.motoria.listing.dto.ListingPublicationResponse;
import ai.motoria.listing.dto.ListingResponse;
import ai.motoria.listing.event.ListingEventProducer;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.mapper.ListingMapper;
import ai.motoria.listing.repository.ListingRepository;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-publicacion-pagada: the seller declares the vehicle, pays, and only then is the registry queried; the registry
 * never blocks the publication, it sets the trust level and tells the seller to finish the transfer when needed.
 */
class ListingPaidPublicationTest {

    private static final String SELLER_HASH = "hash-seller";
    private final UUID sellerId = UUID.randomUUID();

    private VehicleRegistryPort vehicleRegistryPort;
    private UserIdentityPort userIdentityPort;
    private NotificationPort notificationPort;
    private ListingRepository listingRepository;
    private ListingRegistryReconciler reconciler;
    private ListingRegistryCheckService checkService;
    private ListingPublicationSettings settings;

    @BeforeEach
    void setUp() {
        vehicleRegistryPort = mock(VehicleRegistryPort.class);
        userIdentityPort = mock(UserIdentityPort.class);
        notificationPort = mock(NotificationPort.class);
        listingRepository = mock(ListingRepository.class);

        reconciler = new ListingRegistryReconciler();
        reconciler.vehicleRegistryPort = vehicleRegistryPort;
        reconciler.userIdentityPort = userIdentityPort;
        reconciler.listingCatalogService = mock(ListingCatalogService.class);

        settings = new ListingPublicationSettings();
        settings.fee = Optional.of(BigDecimal.valueOf(5000));
        settings.currency = "CRC";
        settings.batch = 20;
        settings.maxAttempts = 2;
        settings.retryAfter = Duration.ofMinutes(15);

        checkService = new ListingRegistryCheckService();
        checkService.listingRepository = listingRepository;
        checkService.vehicleRegistryPort = vehicleRegistryPort;
        checkService.registryReconciler = reconciler;
        checkService.notificationPort = notificationPort;
        checkService.listingEventProducer = mock(ListingEventProducer.class);
        checkService.settings = settings;

        when(userIdentityPort.findIdentity(sellerId))
                .thenReturn(Optional.of(new UserIdentitySnapshot(sellerId, 2, SELLER_HASH, "CR")));
    }

    @Test
    void paymentSendsTheListingToReviewAndQueuesTheRegistryCheckOnce() {
        Listing listing = declaredDraft();
        UUID chargeId = UUID.randomUUID();
        listing.awaitPublicationPayment(chargeId);

        assertTrue(listing.publicationPaid(chargeId, Instant.now()));
        assertEquals(ListingStatus.PENDING_REVIEW, listing.getStatus());
        assertEquals(RegistryCheckStatus.PENDING, listing.getRegistryCheckStatus());
        // Redelivered event of the same charge: accepted, nothing changes; another charge must be refunded.
        assertTrue(listing.publicationPaid(chargeId, Instant.now()));
        assertFalse(listing.publicationPaid(UUID.randomUUID(), Instant.now()));
    }

    @Test
    void unpaidChargeLetsTheSellerPayAgain() {
        Listing listing = declaredDraft();
        UUID chargeId = UUID.randomUUID();
        listing.awaitPublicationPayment(chargeId);

        listing.publicationUnpaid(chargeId);

        assertNull(listing.getPublicationChargeId());
        assertEquals(ListingStatus.DRAFT, listing.getStatus());
        assertFalse(listing.publicationPaid(chargeId, Instant.now()));
    }

    @Test
    void ownerConfirmedGivesRegistryVerifiedAndReportsTheCorrectedValues() {
        Listing listing = paidListing();
        when(vehicleRegistryPort.findVehicle(listing.getVehicleId()))
                .thenReturn(Optional.of(verifiedVehicle(listing.getVehicleId(), "TOYOTA", "RAV 4", "2019")));
        when(vehicleRegistryPort.checkOwnership(listing.getVehicleId(), SELLER_HASH)).thenReturn(OwnershipMatch.MATCH);
        when(listingRepository.findByIdOptional(listing.getId(), LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(Optional.of(listing));

        checkService.apply(listing.getId(), RegistryCheckAnswer.DATA, Instant.now());

        assertEquals(RegistryCheckStatus.DONE, listing.getRegistryCheckStatus());
        assertEquals(TrustLevel.REGISTRY_VERIFIED, listing.getTrustLevel());
        assertEquals(OwnershipMatch.MATCH, listing.getSellerOwnership());
        // "Rav4" vs "RAV 4" is the same model; the year 2018 declared becomes the official 2019.
        assertEquals(List.of("YEAR"), listing.registryCorrectionList());
        assertEquals(2019, listing.getModelYear());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(notificationPort).notify(eq(sellerId), eq(NotificationType.LISTING_REGISTRY_CHECKED),
                anyString(), body.capture(), eq("/my-listings"));
        assertTrue(body.getValue().contains("Corregimos año"));
    }

    @Test
    void declaredIdentityNumberIsNotComparedWithTheRegistryOwner() {
        // LEVEL_1: the identity number was only typed in the profile, it proves nothing.
        when(userIdentityPort.findIdentity(sellerId))
                .thenReturn(Optional.of(new UserIdentitySnapshot(sellerId, 1, SELLER_HASH, "CR")));
        Listing listing = paidListing();
        when(vehicleRegistryPort.findVehicle(listing.getVehicleId()))
                .thenReturn(Optional.of(verifiedVehicle(listing.getVehicleId(), "TOYOTA", "RAV 4", "2019")));
        when(vehicleRegistryPort.checkOwnership(listing.getVehicleId(), SELLER_HASH)).thenReturn(OwnershipMatch.MATCH);
        when(listingRepository.findByIdOptional(listing.getId(), LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(Optional.of(listing));

        checkService.apply(listing.getId(), RegistryCheckAnswer.DATA, Instant.now());

        assertEquals(TrustLevel.NONE, listing.getTrustLevel());
        assertEquals(OwnershipMatch.UNKNOWN, listing.getSellerOwnership());
        verify(vehicleRegistryPort, never()).checkOwnership(any(), any());
    }

    @Test
    void sellerWhoIsNotTheOwnerKeepsTheListingWithLowTrustAndIsToldToTransfer() {
        Listing listing = paidListing();
        when(vehicleRegistryPort.findVehicle(listing.getVehicleId()))
                .thenReturn(Optional.of(verifiedVehicle(listing.getVehicleId(), "TOYOTA", "RAV4", "2018")));
        when(vehicleRegistryPort.checkOwnership(listing.getVehicleId(), SELLER_HASH)).thenReturn(OwnershipMatch.MISMATCH);
        when(listingRepository.findByIdOptional(listing.getId(), LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(Optional.of(listing));

        checkService.apply(listing.getId(), RegistryCheckAnswer.DATA, Instant.now());

        assertEquals(ListingStatus.PENDING_REVIEW, listing.getStatus());
        assertEquals(TrustLevel.NONE, listing.getTrustLevel());
        assertEquals(OwnershipMatch.MISMATCH, listing.getSellerOwnership());
        assertTrue(listing.registryCorrectionList().isEmpty());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(notificationPort).notify(eq(sellerId), eq(NotificationType.LISTING_REGISTRY_CHECKED),
                anyString(), body.capture(), eq("/my-listings"));
        assertTrue(body.getValue().contains("traspaso"));
    }

    @Test
    void registryDownIsRetriedAndThenGivesUpWithoutBlocking() {
        Listing listing = paidListing();
        when(listingRepository.findByIdOptional(listing.getId(), LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(Optional.of(listing));

        checkService.apply(listing.getId(), RegistryCheckAnswer.RETRY, Instant.now());
        assertEquals(RegistryCheckStatus.PENDING, listing.getRegistryCheckStatus());
        verify(notificationPort, never()).notify(any(), any(), anyString(), anyString(), anyString());

        checkService.apply(listing.getId(), RegistryCheckAnswer.RETRY, Instant.now());
        assertEquals(RegistryCheckStatus.UNAVAILABLE, listing.getRegistryCheckStatus());
        assertEquals(ListingStatus.PENDING_REVIEW, listing.getStatus());
        verify(notificationPort).notify(eq(sellerId), eq(NotificationType.LISTING_REGISTRY_CHECKED),
                anyString(), anyString(), eq("/my-listings"));
    }

    @Test
    void waitingForTheAnalystCountsNoAttempt() {
        Listing listing = paidListing();
        when(listingRepository.findByIdOptional(listing.getId(), LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(Optional.of(listing));

        checkService.apply(listing.getId(), RegistryCheckAnswer.WAITING, Instant.now());

        assertEquals(RegistryCheckStatus.PENDING, listing.getRegistryCheckStatus());
        assertEquals(0, listing.getRegistryCheckAttempts());
    }

    @Test
    void withAFeeSubmitOpensTheChargeAndKeepsTheDraftWithoutQueryingTheRegistry() {
        Listing listing = declaredDraft();
        ListingService service = listingService(listing);
        ChargePort chargePort = service.chargePort;
        ChargeSnapshot charge = new ChargeSnapshot(UUID.randomUUID(), ChargePurpose.LISTING_PUBLICATION,
                listing.getId(), "PENDING", BigDecimal.valueOf(5000), "CRC", "https://pay.example/x",
                Instant.now().plusSeconds(1800));
        when(chargePort.available(ChargePurpose.LISTING_PUBLICATION)).thenReturn(true);
        when(chargePort.open(any(ChargeRequest.class))).thenReturn(charge);

        ListingResponse response = service.submitForReview(listing.getId());

        assertEquals(ListingStatus.DRAFT, listing.getStatus());
        assertEquals(charge.id(), listing.getPublicationChargeId());
        assertEquals(RegistryCheckStatus.NOT_REQUESTED, listing.getRegistryCheckStatus());
        assertEquals("https://pay.example/x", response.publication().checkoutUrl());
        assertEquals(0, BigDecimal.valueOf(5000).compareTo(response.publication().fee()));
        verify(vehicleRegistryPort, never()).checkForListing(any(), any());

        // A second submit reuses the open charge instead of opening another one.
        when(chargePort.find(charge.id())).thenReturn(Optional.of(charge));
        service.submitForReview(listing.getId());
        verify(chargePort).open(any(ChargeRequest.class));
    }

    @Test
    void withAFeeButNoPaymentProviderSubmitIsRefused() {
        Listing listing = declaredDraft();
        ListingService service = listingService(listing);
        when(service.chargePort.available(ChargePurpose.LISTING_PUBLICATION)).thenReturn(false);

        BusinessRuleException exception = assertThrows(BusinessRuleException.class,
                () -> service.submitForReview(listing.getId()));

        assertEquals(ListingErrorCodes.LISTING_PAYMENT_NOT_AVAILABLE, exception.getCode());
        assertEquals(ListingStatus.DRAFT, listing.getStatus());
    }

    @Test
    void withoutAFeeSubmitGoesToReviewAndQueuesTheCheck() {
        settings.fee = Optional.empty();
        Listing listing = declaredDraft();
        ListingService service = listingService(listing);

        service.submitForReview(listing.getId());

        assertEquals(ListingStatus.PENDING_REVIEW, listing.getStatus());
        assertEquals(RegistryCheckStatus.PENDING, listing.getRegistryCheckStatus());
        verify(service.chargePort, never()).open(any());
    }

    @Test
    void paidChargeGoesThroughThePaidServicePort() {
        Listing listing = declaredDraft();
        UUID chargeId = UUID.randomUUID();
        listing.awaitPublicationPayment(chargeId);
        ListingPublicationPayments payments = new ListingPublicationPayments();
        payments.listingRepository = listingRepository;
        payments.listingEventProducer = mock(ListingEventProducer.class);
        when(listingRepository.findByIdOptional(listing.getId(), LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(Optional.of(listing));

        assertEquals(ChargePurpose.LISTING_PUBLICATION, payments.purpose());
        assertTrue(payments.onPaid(listing.getId(), chargeId));

        assertEquals(ListingStatus.PENDING_REVIEW, listing.getStatus());
        assertEquals(RegistryCheckStatus.PENDING, listing.getRegistryCheckStatus());
        verify(payments.listingEventProducer).listingUpdated(listing);
    }

    @Test
    void declaredValuesOnlyDifferWhenTheyReallyDiffer() {
        assertFalse(ListingRegistryReconciler.differs("Rav4", "RAV 4"));
        assertFalse(ListingRegistryReconciler.differs("Peugeot", "PEUGEOT"));
        assertFalse(ListingRegistryReconciler.differs(null, "TOYOTA"));
        assertTrue(ListingRegistryReconciler.differs("Hyundai", "KIA"));
    }

    private ListingService listingService(Listing listing) {
        ListingService service = new ListingService();
        service.listingAccess = mock(ListingAccess.class);
        service.listingPublicationGuard = mock(ListingPublicationGuard.class);
        service.listingEventProducer = mock(ListingEventProducer.class);
        service.listingMapper = mock(ListingMapper.class);
        service.vehicleRegistryPort = vehicleRegistryPort;
        service.listingVehicleViews = ListingVehicleViews.over(vehicleRegistryPort);
        service.publicationSettings = settings;
        service.chargePort = mock(ChargePort.class);
        when(service.listingAccess.find(listing.getId())).thenReturn(listing);
        when(service.listingMapper.toResponse(eq(listing), any(), eq(true))).thenAnswer(invocation -> response(listing));
        return service;
    }

    private static ListingResponse response(Listing listing) {
        ListingPublicationResponse publication = new ListingPublicationResponse(null, null, listing.isPublicationPaid(),
                listing.getPublicationChargeId() != null, null, listing.getRegistryCheckStatus(),
                listing.getSellerOwnership(), listing.registryCorrectionList());
        return new ListingResponse(listing.getId(), listing.getStatus(), null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, false, null, null, null, List.of(), null,
                null, null, null, null, null, false, null, null, null, null, null, null, null, null, null,
                publication, null, null, null, null, false, null);
    }

    private Listing declaredDraft() {
        Listing listing = Listing.create(sellerId, UUID.randomUUID(), "CR", ListingCategory.CAR, "Title", "Description",
                BigDecimal.valueOf(10000000), "CRC", 50000);
        listing.declareVehicle("Toyota", "Rav4", 2018, Fuel.GASOLINE);
        return listing;
    }

    private Listing paidListing() {
        Listing listing = declaredDraft();
        UUID chargeId = UUID.randomUUID();
        listing.awaitPublicationPayment(chargeId);
        listing.publicationPaid(chargeId, Instant.now());
        return listing;
    }

    private static VehicleSnapshot verifiedVehicle(UUID vehicleId, String brand, String model, String year) {
        return new VehicleSnapshot(vehicleId, "CR", "BXY123", VehicleSnapshot.STATUS_VERIFIED, false, null,
                Instant.now(), List.of(
                attribute("BRAND", brand), attribute("MODEL", model), attribute("YEAR", year),
                attribute("FUEL", "GASOLINA")));
    }

    private static VehicleAttributeSnapshot attribute(String key, String value) {
        return new VehicleAttributeSnapshot(key, value, "AGREEMENT", true);
    }
}
