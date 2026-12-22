package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.CarService;
import ai.motoria.carservice.domain.CarServiceTestData;
import ai.motoria.carservice.domain.PartnerQuote;
import ai.motoria.carservice.domain.PartnerQuoteStatus;
import ai.motoria.carservice.domain.QuoteRequest;
import ai.motoria.carservice.domain.QuoteRequestStatus;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.dto.ServiceRequests;
import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.carservice.repository.PartnerQuoteRepository;
import ai.motoria.carservice.repository.QuoteRequestRepository;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.GeoPlace;
import ai.motoria.common.port.GeoPlacePort;
import ai.motoria.common.port.InspectionDamageQuotePort;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.PartnerAgendaPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-servicios-carro: a body and paint request goes to the nearest shops within the radius; each one only sees what
 * was sent to it; the customer accepts one quote and pays the quoted price.
 */
class QuoteServiceTest {

    private final CarServiceFixture fixture = new CarServiceFixture();
    private final QuoteService quotes = new QuoteService();
    private final List<PartnerQuote> sent = new ArrayList<>();
    private final PartnerAgendaPort.PartnerCard near = card(9.9253, -84.0712);
    private final PartnerAgendaPort.PartnerCard alsoNear = card(9.9324, -84.1861);
    private final PartnerAgendaPort.PartnerCard far = card(10.6350, -85.4377);

    @BeforeEach
    void setUp() {
        quotes.requests = mock(QuoteRequestRepository.class);
        quotes.quotes = mock(PartnerQuoteRepository.class);
        quotes.services = fixture.bookings.services;
        quotes.bookings = fixture.bookings.bookings;
        quotes.settingsRepository = fixture.bookings.settingsRepository;
        quotes.agenda = fixture.bookings.agenda;
        quotes.geo = mock(GeoPlacePort.class);
        quotes.media = mock(MediaPort.class);
        quotes.damages = mock(InspectionDamageQuotePort.class);
        quotes.notifications = fixture.bookings.notifications;
        quotes.vehicles = fixture.bookings.vehicles;
        quotes.directory = fixture.bookings.directory;
        quotes.bookingService = fixture.bookings;
        quotes.currentUser = fixture.bookings.currentUser;
        quotes.clock = () -> CarServiceFixture.NOW;
        fixture.vehicle(VehicleSize.SUV);
        when(quotes.geo.find("101")).thenReturn(Optional.of(new GeoPlace("SAN_JOSE", "101", "San José", null, null,
                9.93333, -84.0833)));
        List<CarService> shops = List.of(CarServiceTestData.bodyPaint(near.id()),
                CarServiceTestData.bodyPaint(alsoNear.id()), CarServiceTestData.bodyPaint(far.id()));
        when(quotes.services.active(ServiceCategory.BODY_PAINT)).thenReturn(shops);
        when(quotes.agenda.findAll(anyCollection())).thenReturn(List.of(far, alsoNear, near));
        when(quotes.agenda.operatorsOf(any())).thenReturn(List.of());
        when(quotes.bookings.ratings(anyCollection())).thenReturn(Map.of());
        org.mockito.Mockito.doAnswer(call -> {
            Object entity = call.getArgument(0);
            if (entity instanceof PartnerQuote quote) {
                sent.add(quote);
            }
            return null;
        }).when(quotes.quotes).persist(any(PartnerQuote.class));
    }

    @Test
    void theRequestGoesToTheShopsWithinTheRadiusNearestFirst() {
        List<UUID> photos = ownPhotos(3);
        ServiceViews.QuoteRequest view = quotes.create(request(photos));

        assertEquals(2, sent.size());
        assertEquals(near.id(), sent.get(0).getPartnerId());
        assertEquals(alsoNear.id(), sent.get(1).getPartnerId());
        assertEquals("OPEN", view.status());
        assertEquals(CarServiceFixture.NOW.plus(Duration.ofHours(24)), view.respondBy());
    }

    @Test
    void anotherPersonsPhotoCannotBeAttached() {
        List<UUID> photos = ownPhotos(2);
        UUID foreign = UUID.randomUUID();
        when(quotes.media.findMedia(foreign)).thenReturn(Optional.of(new MediaSnapshot(foreign, UUID.randomUUID(),
                "SERVICE_PHOTO", null, "CONFIRMED", "image/jpeg", null, null, false)));
        List<UUID> all = new ArrayList<>(photos);
        all.add(foreign);
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> quotes.create(request(all)));
        assertEquals(CarServiceErrorCodes.SERVICES_QUOTE_PHOTOS, error.getCode());
        assertTrue(sent.isEmpty());
    }

    @Test
    void aListingPhotoIsNotAServicePhoto() {
        List<UUID> photos = ownPhotos(2);
        UUID listingPhoto = UUID.randomUUID();
        when(quotes.media.findMedia(listingPhoto)).thenReturn(Optional.of(new MediaSnapshot(listingPhoto,
                fixture.customer, "LISTING_PHOTO", "FRONT", "CONFIRMED", "image/jpeg", null, null, false)));
        List<UUID> all = new ArrayList<>(photos);
        all.add(listingPhoto);
        assertThrows(BusinessRuleException.class, () -> quotes.create(request(all)));
    }

    @Test
    void lessThanThreePhotosIsNotEnough() {
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> quotes.create(
                request(ownPhotos(2))));
        assertEquals(CarServiceErrorCodes.SERVICES_QUOTE_PHOTOS, error.getCode());
    }

    @Test
    void aCustomerKeepsAtMostThreeOpenRequests() {
        when(quotes.requests.openOf(fixture.customer)).thenReturn(3L);
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> quotes.create(
                request(ownPhotos(3))));
        assertEquals(CarServiceErrorCodes.SERVICES_QUOTE_LIMIT, error.getCode());
    }

    @Test
    void withoutShopsNearbyTheRequestIsNotSent() {
        when(quotes.agenda.findAll(anyCollection())).thenReturn(List.of(far));
        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> quotes.create(
                request(ownPhotos(3))));
        assertEquals(CarServiceErrorCodes.SERVICES_NO_PARTNERS_NEARBY, error.getCode());
    }

    @Test
    void theDamageOfSomeoneElsesInspectionIsNotFound() {
        UUID inspection = UUID.randomUUID();
        when(quotes.damages.damagesOfOwner(inspection, fixture.customer)).thenReturn(List.of());
        ServiceRequests.CreateQuote fromInspection = new ServiceRequests.CreateQuote(ServiceCategory.BODY_PAINT, null,
                "Golpe en la puerta trasera derecha", List.of(), null, "101", null, null, inspection, null);
        assertThrows(NotFoundException.class, () -> quotes.create(fromInspection));
    }

    @Test
    void theDamageOfTheOwnersInspectionFillsTheRequest() {
        UUID inspection = UUID.randomUUID();
        UUID finding = UUID.randomUUID();
        UUID photo = UUID.randomUUID();
        when(quotes.damages.damagesOfOwner(inspection, fixture.customer)).thenReturn(List.of(
                new InspectionDamageQuotePort.Damage(finding, "REAR_DOOR_RIGHT", "DENT", "MODERATE",
                        new BigDecimal("120000"), new BigDecimal("220000"), List.of(photo))));
        ArgumentCaptor<QuoteRequest> saved = ArgumentCaptor.forClass(QuoteRequest.class);
        quotes.create(new ServiceRequests.CreateQuote(ServiceCategory.BODY_PAINT, null,
                "Golpe en la puerta trasera derecha", List.of(), null, "101", null, null, inspection, finding));
        verify(quotes.requests).persist(saved.capture());
        assertEquals(List.of(photo), saved.getValue().getPhotos());
        assertEquals(finding, saved.getValue().getFindingId());
    }

    @Test
    void aPartnerOnlySeesTheQuotesSentToIt() {
        PartnerQuote quote = PartnerQuote.sendTo(UUID.randomUUID(), near.id(), BigDecimal.ONE);
        when(quotes.quotes.findById(quote.getId())).thenReturn(quote);
        when(quotes.agenda.partnersOfOperator(fixture.customer)).thenReturn(List.of(far.id()));
        assertThrows(NotFoundException.class, () -> quotes.inboxOne(quote.getId()));
        assertThrows(NotFoundException.class, () -> quotes.answer(quote.getId(), new ServiceRequests.Answer(
                new BigDecimal("185000"), 4, "1 año", null)));
        verify(quotes.notifications, never()).notify(any(), any(), any(), any(), any());
    }

    @Test
    void theCustomerAcceptsAQuoteAndPaysTheQuotedPrice() {
        QuoteRequest request = QuoteRequest.open(new QuoteRequest.Draft(fixture.customer, ServiceCategory.BODY_PAINT,
                null, "Golpe en la puerta trasera derecha", ownPhotos(3), "Montero", VehicleSize.SUV, null, "101",
                "San José", null, null, null, null, null, null, null, null), CarServiceFixture.NOW.plus(
                Duration.ofHours(20)));
        PartnerQuote quote = PartnerQuote.sendTo(request.getId(), near.id(), BigDecimal.ONE);
        quote.answer(new BigDecimal("185000"), 4, "1 año", null, UUID.randomUUID(), CarServiceFixture.NOW);
        PartnerQuote other = PartnerQuote.sendTo(request.getId(), alsoNear.id(), BigDecimal.TEN);
        CarService shop = CarServiceTestData.bodyPaint(near.id());
        when(quotes.requests.findForUpdate(request.getId())).thenReturn(request);
        when(quotes.quotes.findById(quote.getId())).thenReturn(quote);
        when(quotes.quotes.ofRequest(request.getId())).thenReturn(List.of(quote, other));
        when(quotes.services.active(ServiceCategory.BODY_PAINT)).thenReturn(List.of(shop));

        Instant start = CarServiceFixture.NOW.plus(Duration.ofDays(2));
        ServiceViews.Booking booking = quotes.accept(request.getId(), new ServiceRequests.AcceptQuote(quote.getId(),
                start));

        assertEquals(CarServiceFixture.crc(185000), booking.total());
        ArgumentCaptor<ChargeRequest> charge = ArgumentCaptor.forClass(ChargeRequest.class);
        verify(fixture.bookings.chargePort).open(charge.capture());
        assertEquals(CarServiceFixture.crc(185000), charge.getValue().amount());
        assertEquals(PartnerQuoteStatus.ACCEPTED, quote.getStatus());
        assertEquals(PartnerQuoteStatus.NOT_CHOSEN, other.getStatus());
        assertEquals(QuoteRequestStatus.BOOKED, request.getStatus());

        // Another customer cannot accept it.
        when(fixture.bookings.currentUser.id()).thenReturn(UUID.randomUUID());
        assertThrows(NotFoundException.class, () -> quotes.accept(request.getId(),
                new ServiceRequests.AcceptQuote(quote.getId(), start)));
    }

    @Test
    void eachAnsweredQuoteNamesTheShopServiceWhoseAgendaIsOffered() {
        QuoteRequest request = QuoteRequest.open(new QuoteRequest.Draft(fixture.customer, ServiceCategory.BODY_PAINT,
                null, "Golpe en la puerta trasera derecha", ownPhotos(3), "Montero", VehicleSize.SUV, null, "101",
                "San José", null, null, null, null, null, null, null, null), CarServiceFixture.NOW.plus(
                Duration.ofHours(20)));
        PartnerQuote answered = PartnerQuote.sendTo(request.getId(), near.id(), BigDecimal.ONE);
        answered.answer(new BigDecimal("185000"), 4, "1 año", null, UUID.randomUUID(), CarServiceFixture.NOW);
        PartnerQuote pending = PartnerQuote.sendTo(request.getId(), alsoNear.id(), BigDecimal.TEN);
        CarService shop = CarServiceTestData.bodyPaint(near.id());
        when(quotes.requests.findById(request.getId())).thenReturn(request);
        when(quotes.quotes.ofRequest(request.getId())).thenReturn(List.of(answered, pending));
        when(quotes.services.active(ServiceCategory.BODY_PAINT)).thenReturn(List.of(shop));

        ServiceViews.QuoteRequest view = quotes.mineOne(request.getId());

        assertEquals(1, view.quotes().size());
        assertEquals(shop.getId(), view.quotes().get(0).serviceId());
        // Someone else's request is not found (no IDOR).
        when(fixture.bookings.currentUser.id()).thenReturn(UUID.randomUUID());
        assertThrows(NotFoundException.class, () -> quotes.mineOne(request.getId()));
    }

    @Test
    void anUnpaidBookingOfAQuoteLetsTheCustomerChooseAgain() {
        QuoteRequest request = QuoteRequest.open(new QuoteRequest.Draft(fixture.customer, ServiceCategory.BODY_PAINT,
                null, "Golpe en la puerta trasera derecha", ownPhotos(3), "Montero", VehicleSize.SUV, null, "101",
                "San José", null, null, null, null, null, null, null, null), CarServiceFixture.NOW.plus(
                Duration.ofHours(20)));
        PartnerQuote quote = PartnerQuote.sendTo(request.getId(), near.id(), BigDecimal.ONE);
        quote.answer(new BigDecimal("185000"), 4, "1 año", null, UUID.randomUUID(), CarServiceFixture.NOW);
        quote.accept();
        CarService shop = CarServiceTestData.bodyPaint(near.id());
        ServiceBooking booking = ServiceBooking.hold(new ServiceBooking.Terms(fixture.customer, shop, VehicleSize.SUV,
                        "Montero", null, null, CarServiceFixture.NOW.plus(Duration.ofDays(2)),
                        CarServiceFixture.NOW.plus(Duration.ofDays(3)), false, null, null, null),
                ai.motoria.carservice.domain.PriceBreakdown.of(new BigDecimal("185000"), BigDecimal.ZERO, null, null,
                        new BigDecimal("12")), new ServiceBooking.Origin(null, null, quote.getId(), false),
                CarServiceFixture.NOW);
        request.book(booking.getId());
        when(quotes.quotes.findById(quote.getId())).thenReturn(quote);
        when(quotes.requests.findById(request.getId())).thenReturn(request);
        when(quotes.quotes.ofRequest(request.getId())).thenReturn(List.of(quote));

        quotes.bookingUnpaid(booking);

        assertEquals(QuoteRequestStatus.OPEN, request.getStatus());
        assertEquals(PartnerQuoteStatus.ANSWERED, quote.getStatus());
    }

    private ServiceRequests.CreateQuote request(List<UUID> photos) {
        return new ServiceRequests.CreateQuote(ServiceCategory.BODY_PAINT, null,
                "Golpe en la puerta trasera derecha y raspón", photos, null, "101", null, null, null, null);
    }

    private List<UUID> ownPhotos(int count) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            UUID id = UUID.randomUUID();
            when(quotes.media.findMedia(id)).thenReturn(Optional.of(new MediaSnapshot(id, fixture.customer,
                    "SERVICE_PHOTO", null, "CONFIRMED", "image/jpeg", null, null, false)));
            ids.add(id);
        }
        return ids;
    }

    private static PartnerAgendaPort.PartnerCard card(double lat, double lon) {
        return new PartnerAgendaPort.PartnerCard(UUID.randomUUID(), "Taller", "BODY_PAINT", "SAN_JOSE", "Dirección",
                BigDecimal.valueOf(lat), BigDecimal.valueOf(lon), true);
    }
}
