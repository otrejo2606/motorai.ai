package ai.motoria.inspection.service;

import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.port.ListingInspectionPort;
import ai.motoria.common.port.ListingInspectionSnapshot;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.TiveReaderPort;
import ai.motoria.common.port.VehicleAttributeSnapshot;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.inspection.domain.TiveCard;
import ai.motoria.inspection.domain.TiveCardParser;
import ai.motoria.inspection.domain.TiveCardStatus;
import ai.motoria.inspection.domain.TiveCheckLevel;
import ai.motoria.inspection.domain.TiveData;
import ai.motoria.inspection.domain.TiveOutcome;
import ai.motoria.inspection.dto.TiveViews;
import ai.motoria.inspection.integration.TiveFileExtractor;
import ai.motoria.inspection.repository.InspectionRepository;
import ai.motoria.inspection.repository.TiveCardRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

/** add-lectura-tive-dekra: upload by the seller, AI only for photos, public masking and the analyst's confirmation. */
class TiveCardServiceTest {

    private static final UUID SELLER = UUID.randomUUID();
    private static final UUID LISTING = UUID.randomUUID();
    private static final UUID VEHICLE = UUID.randomUUID();

    private static byte[] resource(String name) {
        try (InputStream input = TiveCardServiceTest.class.getClassLoader().getResourceAsStream("tive/" + name)) {
            return input.readAllBytes();
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static TiveViews.CardInput input(String name) {
        return new TiveViews.CardInput(name, Base64.getEncoder().encodeToString(resource(name)));
    }

    static ObjectMapper mapper() {
        return new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    private static TiveCardService service(UUID user, String status) {
        TiveCardService service = new TiveCardService();
        service.repository = mock(TiveCardRepository.class);
        service.listingPort = mock(ListingInspectionPort.class);
        service.vehicleRegistryPort = mock(VehicleRegistryPort.class);
        service.inspectionRepository = mock(InspectionRepository.class);
        service.mediaPort = mock(MediaPort.class);
        service.readerPort = mock(TiveReaderPort.class);
        service.settings = new TiveSettings();
        service.currentUser = mock(CurrentUser.class);
        service.objectMapper = mapper();
        when(service.currentUser.optionalId()).thenReturn(Optional.ofNullable(user));
        when(service.listingPort.findForInspection(LISTING)).thenReturn(Optional.of(new ListingInspectionSnapshot(
                LISTING, SELLER, VEHICLE, "CR", status, 60000, List.of(), "CAR", "Toyota", "TOYOTA", 2019)));
        when(service.vehicleRegistryPort.findVehicle(VEHICLE)).thenReturn(Optional.of(new VehicleSnapshot(VEHICLE, "CR",
                "TVE-101", "REGISTRY_VERIFIED", false, null, Instant.now(), List.of(
                new VehicleAttributeSnapshot("VIN", "9ZZTVE01FAV000101", "REGISTRY", true),
                new VehicleAttributeSnapshot("MODEL", "RAV4", "REGISTRY", true)))));
        when(service.inspectionRepository.listCompletedByListing(LISTING)).thenReturn(List.of());
        return service;
    }

    @Test
    void previewOfATextCardUsesTheRulesOnly() {
        TiveCardService service = service(SELLER, "DRAFT");

        TiveViews.Preview preview = service.preview(LISTING, input("01-favorable.txt"));

        assertEquals("RULES", preview.source());
        assertFalse(preview.aiUsed());
        assertEquals("TVE101", preview.data().plate());
        assertEquals(TiveOutcome.FAVORABLE, preview.assessment().outcome());
        assertEquals(TiveCheckLevel.OK, preview.worstCheck(), preview.checks().toString());
        verify(service.readerPort, never()).read(any());
    }

    @Test
    void previewOfAPhotoAsksTheAiAndNormalizesItsAnswer() {
        TiveCardService service = service(SELLER, "PUBLISHED");
        when(service.readerPort.read(any())).thenReturn(new TiveReaderPort.TiveReading(true, null, null,
                Map.of("plate", "tve 101", "odometerKm", "60.125 Km", "validUntil", "noviembre 2027"),
                List.of(new TiveReaderPort.Defect("8.3", "Llantas", "(8.3.4) Desgaste", "leve")), List.of()));

        TiveViews.Preview preview = service.preview(LISTING, input("06-foto-tive.png"));

        assertEquals("AI", preview.source());
        assertTrue(preview.aiUsed());
        assertEquals("TVE101", preview.data().plate());
        assertEquals(60125, preview.data().odometerKm());
        assertEquals(TiveOutcome.FAVORABLE_MINOR, preview.assessment().outcome());
    }

    @Test
    void onlyTheSellerUploads() {
        TiveCardService service = service(UUID.randomUUID(), "DRAFT");
        when(service.currentUser.hasRole(anyString())).thenReturn(false);

        assertThrows(ForbiddenOperationException.class, () -> service.preview(LISTING, input("01-favorable.txt")));
    }

    private static TiveViews.Preview photoPreview(TiveCardService service) {
        when(service.readerPort.read(any())).thenReturn(new TiveReaderPort.TiveReading(true, null, UUID.randomUUID(),
                Map.of("plate", "tve 202", "odometerKm", "60.125 Km", "validUntil", "noviembre 2027"),
                List.of(new TiveReaderPort.Defect("8.3", "Llantas", "(8.3.4) Desgaste", "leve")), List.of()));
        return service.preview(LISTING, input("06-foto-tive.png"));
    }

    @Test
    void submitKeepsTheFileAsEvidenceAndDoesNotAskTheAiTwice() {
        TiveCardService service = service(SELLER, "DRAFT");
        TiveViews.Preview preview = photoPreview(service);
        assertNotNull(preview.inferenceId());
        assertNotNull(preview.previewToken());

        TiveViews.Card card = service.submit(LISTING, new TiveViews.SubmitRequest(input("06-foto-tive.png"),
                preview.data(), preview.inferenceId(), preview.previewToken()));

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(service.mediaPort).storeGeneratedFile(key.capture(), any(), eq("image/png"));
        assertTrue(key.getValue().startsWith("generated/listing-tive/" + LISTING + "/"));
        assertFalse(key.getValue().contains("06-foto"));
        verify(service.readerPort, times(1)).read(any());
        ArgumentCaptor<TiveCard> stored = ArgumentCaptor.forClass(TiveCard.class);
        verify(service.repository).persist(stored.capture());
        assertEquals(TiveCardStatus.PENDING_REVIEW, card.status());
        assertEquals("AI", card.source());
        assertEquals(preview.inferenceId(), stored.getValue().getAiInferenceId());
        assertEquals("TVE202", card.data().plate());
    }

    @Test
    void valuesWithoutTheServersPreviewOrChangedBySellerAreManual() {
        TiveCardService service = service(SELLER, "DRAFT");
        TiveData proposed = TiveCardParser.parse(new String(resource("02-favorable-leves.txt")));

        TiveViews.Card unsealed = service.submit(LISTING, new TiveViews.SubmitRequest(input("06-foto-tive.png"),
                proposed, UUID.randomUUID(), "00".repeat(32)));
        assertEquals("MANUAL", unsealed.source(), "an inference id the server did not seal is not the AI's reading");

        TiveViews.Preview preview = photoPreview(service);
        TiveData edited = TiveCardParser.parse(new String(resource("02-favorable-leves.txt")));
        TiveViews.Card changed = service.submit(LISTING, new TiveViews.SubmitRequest(input("06-foto-tive.png"),
                edited, preview.inferenceId(), preview.previewToken()));
        assertEquals("MANUAL", changed.source(), "values changed by the seller are not the AI's reading");
        assertEquals("TVE202", changed.data().plate());
    }

    @Test
    void thePublicSeesTheConfirmedCardWithoutPlateVinOrNumber() {
        TiveCardService service = service(null, "PUBLISHED");
        TiveData data = TiveCardParser.parse(new String(resource("02-favorable-leves.txt")));
        TiveCard card = TiveCard.upload(UUID.randomUUID(), LISTING, VEHICLE, SELLER, "k", "x.pdf", "application/pdf", 10,
                "h", "RULES", null, service.json(data));
        card.confirm(service.json(data), data, ai.motoria.inspection.domain.TivePolicy.assess(data,
                service.settings.policy(), TiveCardService.today()), "analyst", null, Instant.now());
        when(service.repository.findConfirmed(LISTING)).thenReturn(Optional.of(card));

        TiveViews.ListingTive tive = service.forListing(LISTING);

        assertNull(tive.pending());
        assertNull(tive.verified().data().plate());
        assertNull(tive.verified().data().vin());
        assertNull(tive.verified().data().cardNumber());
        assertTrue(tive.verified().checks().isEmpty());
        assertEquals(2, tive.verified().data().defects().size());
    }

    @Test
    void anUnpublishedListingShowsNothingToThePublic() {
        TiveCardService service = service(null, "DRAFT");

        assertNull(service.forListing(LISTING).verified());
        verify(service.repository, never()).findConfirmed(any());
    }

    @Test
    void confirmingUpdatesTheListingRtvWithTheCorrectedData() {
        TiveCardService service = service(UUID.randomUUID(), "PUBLISHED");
        TiveData read = TiveCardParser.parse(new String(resource("03-desfavorable-grave.txt")));
        TiveCard card = TiveCard.upload(UUID.randomUUID(), LISTING, VEHICLE, SELLER, "k", "x.txt", "text/plain", 10, "h",
                "RULES", null, service.json(read));
        when(service.repository.findByIdOptional(card.getId())).thenReturn(Optional.of(card));
        when(service.repository.findConfirmed(LISTING)).thenReturn(Optional.empty());

        TiveViews.Review review = service.confirm(card.getId(), new TiveViews.ConfirmRequest(read, "Revisada"));

        assertEquals(TiveCardStatus.CONFIRMED, review.card().status());
        assertEquals(TiveOutcome.UNFAVORABLE, card.getOutcome());
        verify(service.listingPort).recordVerifiedRtv(LISTING, false);
    }

    @Test
    void theSellerCannotConfirmTheirOwnCard() {
        TiveCardService service = service(SELLER, "PUBLISHED");
        TiveData read = TiveCardParser.parse(null);
        TiveCard card = TiveCard.upload(UUID.randomUUID(), LISTING, VEHICLE, SELLER, "k", null, "text/plain", 10, "h",
                "RULES", null, service.json(read));
        when(service.repository.findByIdOptional(card.getId())).thenReturn(Optional.of(card));

        assertThrows(ForbiddenOperationException.class,
                () -> service.confirm(card.getId(), new TiveViews.ConfirmRequest(read, null)));
    }

    @Test
    void readingOfAScannedCardWhenTheAiFails() {
        TiveCardService service = service(SELLER, "DRAFT");
        when(service.readerPort.read(any())).thenReturn(TiveReaderPort.TiveReading.failed(null, "AI_PROVIDER_UNAVAILABLE"));

        TiveCardService.Reading reading = service.read(LISTING, new TiveFileExtractor.Extracted(new byte[]{1}, "image/png",
                null, "png", List.of("aGVsbG8=")), null);

        assertEquals("AI_PROVIDER_UNAVAILABLE", reading.aiError());
        assertNull(reading.data().plate());
    }
}
