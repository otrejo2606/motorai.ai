package ai.motoria.listing.rest;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.domain.BodyType;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.TrustLevel;
import ai.motoria.listing.domain.VehicleFeature;
import ai.motoria.listing.dto.ListingEquipmentResponse;
import ai.motoria.listing.dto.ListingFacetsResponse;
import ai.motoria.listing.dto.ListingResponse;
import ai.motoria.listing.dto.ListingSearchRequest;
import ai.motoria.listing.dto.ListingSummaryResponse;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.exception.ListingNotFoundException;
import ai.motoria.listing.service.ListingCatalogService;
import ai.motoria.listing.service.ListingPhotoService;
import ai.motoria.listing.service.ListingSearchService;
import ai.motoria.listing.service.ListingService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import org.eclipse.microprofile.jwt.JsonWebToken;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@QuarkusTest
class ListingResourceTest {

    @InjectMock
    ListingService listingService;

    @InjectMock
    ListingSearchService listingSearchService;

    @InjectMock
    ListingPhotoService listingPhotoService;

    @InjectMock
    ListingCatalogService listingCatalogService;

    @InjectMock
    ai.motoria.listing.service.ListingContactService listingContactService;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    ValueCommands<String, Long> valueCommands;
    KeyCommands<String> keyCommands;

    @BeforeEach
    void setUp() {
        valueCommands = mock(ValueCommands.class);
        keyCommands = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(valueCommands);
        when(redisDataSource.key()).thenReturn(keyCommands);
        when(valueCommands.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void createShouldReturnCreatedForValidSellerRequest() {
        ListingResponse response = listingResponse();
        when(listingService.create(any())).thenReturn(response);

        given()
                .contentType("application/json")
                .body(validCreateBody())
                .when()
                .post("/listings")
                .then()
                .statusCode(201)
                .header("Location", containsString("/listings/"))
                .body("id", equalTo(response.id().toString()));
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void createShouldAcceptMissingTitleWhileDraft() {
        when(listingService.create(any())).thenReturn(listingResponse());

        given()
                .contentType("application/json")
                .body("""
                        {
                          "vehicleId": "%s",
                          "price": 21000,
                          "mileage": 15000,
                          "province": "SAN_JOSE",
                          "transmission": "MANUAL"
                        }
                        """.formatted(UUID.randomUUID()))
                .when()
                .post("/listings")
                .then()
                .statusCode(201);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void createShouldReturnValidationErrorsWithLeafFields() {
        given()
                .contentType("application/json")
                .body("""
                        {
                          "price": -1,
                          "mileage": 15000,
                          "province": "SAN_JOSE",
                          "transmission": "MANUAL"
                        }
                        """)
                .when()
                .post("/listings")
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"))
                .body("violations.field", hasItem("price"))
                .body("violations.field", hasItem("vehicleId"))
                .body("violations.field", everyItem(not(containsString("."))));
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void createShouldRejectExtraEquipmentTextLongerThan500() {
        given()
                .contentType("application/json")
                .body("""
                        {
                          "vehicleId": "%s",
                          "price": 21000,
                          "mileage": 15000,
                          "province": "SAN_JOSE",
                          "transmission": "MANUAL",
                          "equipment": {
                            "features": ["RADIO"],
                            "featuresExtra": "%s"
                          }
                        }
                        """.formatted(UUID.randomUUID(), "x".repeat(501)))
                .when()
                .post("/listings")
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"))
                .body("violations.field", hasItem("featuresExtra"));
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void createShouldRejectTechnicalSheetNumbersOutOfRange() {
        given()
                .contentType("application/json")
                .body("""
                        {
                          "vehicleId": "%s",
                          "price": 21000,
                          "mileage": 15000,
                          "province": "SAN_JOSE",
                          "transmission": "MANUAL",
                          "equipment": {
                            "features": [],
                            "doors": 9,
                            "engineDisplacementCc": 20
                          }
                        }
                        """.formatted(UUID.randomUUID()))
                .when()
                .post("/listings")
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"))
                .body("violations.field", hasItem("doors"))
                .body("violations.field", hasItem("engineDisplacementCc"));
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void updateShouldReturnBadRequestForUnknownFeatureCode() {
        when(listingService.update(any(), any())).thenThrow(new InvalidRequestException(
                ListingErrorCodes.LISTING_FEATURE_UNKNOWN, "Unknown vehicle feature code", List.of("WARP_DRIVE")));

        given()
                .contentType("application/json")
                .body("""
                        {
                          "price": 21000,
                          "mileage": 15000,
                          "province": "SAN_JOSE",
                          "transmission": "MANUAL",
                          "equipment": { "features": ["RADIO", "WARP_DRIVE"] }
                        }
                        """)
                .when()
                .put("/listings/%s".formatted(UUID.randomUUID()))
                .then()
                .statusCode(400)
                .body("code", equalTo("LISTING_FEATURE_UNKNOWN"))
                .body("details", hasItem("WARP_DRIVE"));
    }

    @Test
    void getByIdShouldReturnTheDeclaredEquipment() {
        ListingResponse response = listingResponse(List.of(VehicleFeature.RADIO, VehicleFeature.ALARM), true);
        when(listingService.getById(response.id())).thenReturn(response);

        given()
                .when()
                .get("/listings/%s".formatted(response.id()))
                .then()
                .statusCode(200)
                .body("equipment.features", contains("RADIO", "ALARM"))
                .body("equipment.featuresExtra", equalTo("Winch"))
                .body("equipment.taxPaid", equalTo(true))
                .body("equipment.bodyType", equalTo("PICKUP"))
                .body("equipment.commercialApplies", equalTo(true));
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void createShouldRejectBuyerRole() {
        given()
                .contentType("application/json")
                .body(validCreateBody())
                .when()
                .post("/listings")
                .then()
                .statusCode(403);
    }

    @Test
    void getByIdShouldBePublic() {
        ListingResponse response = listingResponse();
        when(listingService.getById(response.id())).thenReturn(response);

        given()
                .when()
                .get("/listings/%s".formatted(response.id()))
                .then()
                .statusCode(200)
                .body("id", equalTo(response.id().toString()));
    }

    @Test
    void getByIdShouldReturnNotFoundWhenServiceThrows() {
        UUID listingId = UUID.randomUUID();
        when(listingService.getById(listingId)).thenThrow(new ListingNotFoundException(listingId));

        given()
                .when()
                .get("/listings/%s".formatted(listingId))
                .then()
                .statusCode(404)
                .body("code", equalTo("LISTING_NOT_FOUND"));
    }

    @Test
    void searchShouldBePublicAndReturnAPage() {
        ListingSummaryResponse summary = new ListingSummaryResponse(UUID.randomUUID(), ListingStatus.PUBLISHED, "Toyota",
                BigDecimal.valueOf(21000), "CRC", 2021, 15000, "TOYOTA", "COROLLA", null, TrustLevel.REGISTRY_VERIFIED,
                null, UUID.randomUUID(), null, null, null, null, true, null, null, false, null, null,
                CertificationLevel.PARTNER_INSPECTED, Instant.parse("2027-06-01T00:00:00Z"), null,
                null, null, null, null, null, null, null, null, null, null, "MOT-1001", null, "WITHIN");
        when(listingSearchService.search(any())).thenReturn(new PageResponse<>(List.of(summary), 0, 20, 1));

        given()
                .when()
                .get("/listings?brand=TOYOTA&sort=PRICE_ASC")
                .then()
                .statusCode(200)
                .body("total", equalTo(1))
                .body("page", equalTo(0))
                .body("items[0].brand", equalTo("TOYOTA"))
                .body("items[0].taxPaid", equalTo(true))
                .body("items[0].certificationLevel", equalTo("PARTNER_INSPECTED"))
                // add-disponibilidad-publica-precio-tarjeta: the card reads the stored fair price verdict.
                .body("items[0].fairPricePosition", equalTo("WITHIN"));
    }

    @Test
    void searchShouldPassTheCertificationLevelAsText() {
        when(listingSearchService.search(any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));

        given()
                .when()
                .get("/listings?certification=PARTNER_INSPECTED&certified=true")
                .then()
                .statusCode(200);

        ArgumentCaptor<ListingSearchRequest> captor = ArgumentCaptor.forClass(ListingSearchRequest.class);
        verify(listingSearchService).search(captor.capture());
        assertEquals("PARTNER_INSPECTED", captor.getValue().certification);
        assertEquals("true", captor.getValue().certified);
    }

    @Test
    void searchShouldPassRepeatedParametersAsLists() {
        when(listingSearchService.search(any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));

        given()
                .when()
                .get("/listings?brand=Toyota&brand=Nissan&fuel=DIESEL&drivetrain=FOUR_WD&taxPaid=true")
                .then()
                .statusCode(200);

        ArgumentCaptor<ListingSearchRequest> captor = ArgumentCaptor.forClass(ListingSearchRequest.class);
        verify(listingSearchService).search(captor.capture());
        assertEquals(List.of("Toyota", "Nissan"), captor.getValue().brand);
        assertEquals(List.of("DIESEL"), captor.getValue().fuel);
        assertEquals(List.of("FOUR_WD"), captor.getValue().drivetrain);
        assertEquals("true", captor.getValue().taxPaid);
    }

    @Test
    void searchShouldAnswerTheStableCodeOfAnUnknownValue() {
        when(listingSearchService.search(any())).thenThrow(new InvalidRequestException(
                ListingErrorCodes.LISTING_SEARCH_VALUE_UNKNOWN, "Unknown search value", List.of("fuel=STEAM")));

        given()
                .when()
                .get("/listings?fuel=STEAM")
                .then()
                .statusCode(400)
                .body("code", equalTo("LISTING_SEARCH_VALUE_UNKNOWN"))
                .body("details", hasItem("fuel=STEAM"));
    }

    @Test
    void facetsShouldBePublicAndReturnTheCounts() {
        ListingFacetsResponse facets = new ListingFacetsResponse(3,
                List.of(new ListingFacetsResponse.FacetCount("Toyota", 2), new ListingFacetsResponse.FacetCount("Nissan", 1)),
                List.of(), List.of(), List.of(new ListingFacetsResponse.FacetCount("DIESEL", 3)), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                new ListingFacetsResponse.FlagCounts(1, 0, 0, 2, 1, 3, 2),
                List.of(new ListingFacetsResponse.PriceStats("CRC", BigDecimal.valueOf(5000000),
                        BigDecimal.valueOf(9000000), 3)),
                new ListingFacetsResponse.RangeStats(2015, 2022),
                new ListingFacetsResponse.RangeStats(10000, 90000),
                new ListingFacetsResponse.RangeStats(null, null),
                List.of(new ListingFacetsResponse.FacetCount("AI_INSPECTED", 2),
                        new ListingFacetsResponse.FacetCount("PARTNER_INSPECTED", 1),
                        new ListingFacetsResponse.FacetCount("MOTORIA_CERTIFIED", 0)),
                List.of(new ListingFacetsResponse.CatalogFacetCount("TOYOTA", "Toyota", null, null, null, true, 2),
                        new ListingFacetsResponse.CatalogFacetCount("BMW", "BMW", null, null, null, true, 0)),
                List.of(), List.of());
        when(listingSearchService.facets(any())).thenReturn(facets);

        given()
                .when()
                .get("/listings/facets?brand=Toyota&brand=Nissan")
                .then()
                .statusCode(200)
                .body("total", equalTo(3))
                .body("brands[0].value", equalTo("Toyota"))
                .body("brands[1].count", equalTo(1))
                .body("flags.acceptsTradeIn", equalTo(2))
                .body("flags.notarialTransfer", equalTo(2))
                .body("year.min", equalTo(2015))
                .body("certificationLevels[1].value", equalTo("PARTNER_INSPECTED"))
                .body("certificationLevels[1].count", equalTo(1))
                .body("makes[0].code", equalTo("TOYOTA"))
                .body("makes[1].count", equalTo(0));
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void updateCatalogShouldPassTheChoiceOfTheSeller() {
        UUID listingId = UUID.randomUUID();
        when(listingCatalogService.choose(eq(listingId), any())).thenReturn(listingResponse());

        given()
                .contentType("application/json")
                .body("""
                        {"makeCode": "TOYOTA", "modelCode": "TOYOTA.COROLLA", "versionText": "XEI"}
                        """)
                .when()
                .put("/listings/" + listingId + "/catalog")
                .then()
                .statusCode(200);

        ArgumentCaptor<ai.motoria.listing.dto.ListingCatalogRequest> captor =
                ArgumentCaptor.forClass(ai.motoria.listing.dto.ListingCatalogRequest.class);
        verify(listingCatalogService).choose(eq(listingId), captor.capture());
        assertEquals("TOYOTA.COROLLA", captor.getValue().modelCode());
        assertEquals("XEI", captor.getValue().versionText());
    }

    @Test
    void updateCatalogShouldRequireAuthentication() {
        given()
                .contentType("application/json")
                .body("{}")
                .when()
                .put("/listings/" + UUID.randomUUID() + "/catalog")
                .then()
                .statusCode(401);
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void updateCatalogShouldRejectBuyers() {
        given()
                .contentType("application/json")
                .body("{}")
                .when()
                .put("/listings/" + UUID.randomUUID() + "/catalog")
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void markSoldShouldReturnForbiddenWhenServiceRejectsNonOwner() {
        UUID listingId = UUID.randomUUID();
        when(listingService.markSold(eq(listingId))).thenThrow(new ForbiddenOperationException("Access denied"));

        given()
                .when()
                .patch("/listings/%s/mark-sold".formatted(listingId))
                .then()
                .statusCode(403)
                .body("code", equalTo("FORBIDDEN"));
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void publishShouldRejectSellerRole() {
        given()
                .when()
                .patch("/listings/%s/publish".formatted(UUID.randomUUID()))
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void attachPhotoShouldRejectBuyerRole() {
        given()
                .contentType("application/json")
                .body(mediaBody())
                .when()
                .put("/listings/%s/photos/FRONT".formatted(UUID.randomUUID()))
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void attachPhotoShouldReturnListingForSeller() {
        ListingResponse response = listingResponse();
        when(listingPhotoService.attach(eq(response.id()), eq("FRONT"), any())).thenReturn(response);

        given()
                .contentType("application/json")
                .body(mediaBody())
                .when()
                .put("/listings/%s/photos/FRONT".formatted(response.id()))
                .then()
                .statusCode(200)
                .body("id", equalTo(response.id().toString()));
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void myListingsShouldReturnAPageForSeller() {
        when(listingService.listMine(anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));

        given()
                .when()
                .get("/me/listings")
                .then()
                .statusCode(200)
                .body("total", equalTo(0));
    }

    @Test
    void myListingsShouldRequireAuthentication() {
        given()
                .when()
                .get("/me/listings")
                .then()
                .statusCode(401);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void backofficeListingsShouldRejectSeller() {
        given()
                .when()
                .get("/backoffice/listings?status=PENDING_REVIEW")
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void backofficeListingsShouldReturnAPageForAnalyst() {
        when(listingService.listForBackoffice(eq(ListingStatus.PENDING_REVIEW), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0));

        given()
                .when()
                .get("/backoffice/listings?status=PENDING_REVIEW")
                .then()
                .statusCode(200)
                .body("size", equalTo(20));
    }

    private String mediaBody() {
        return """
                {"mediaId": "%s"}
                """.formatted(UUID.randomUUID());
    }

    private String validCreateBody() {
        return """
                {
                  "vehicleId": "%s",
                  "price": 21000,
                  "mileage": 15000,
                  "province": "SAN_JOSE",
                  "transmission": "MANUAL",
                  "maintenanceHistory": "Agency service",
                  "negotiable": true,
                  "title": "Honda Civic",
                  "description": "Single owner",
                  "equipment": {
                    "features": ["SUNROOF", "ALLOY_WHEELS"],
                    "taxPaid": true,
                    "inspectionCurrent": false,
                    "bodyType": "SEDAN",
                    "doors": 4
                  }
                }
                """.formatted(UUID.randomUUID());
    }

    private ListingResponse listingResponse() {
        return listingResponse(null);
    }

    private ListingResponse listingResponse(List<VehicleFeature> features, Boolean taxPaid) {
        return listingResponse(new ListingEquipmentResponse(features, "Winch", taxPaid, null, BodyType.PICKUP, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, true, false));
    }

    /** add-plan-maestro-comercial D2: «Escribir al vendedor» redirects through the backend; the number is not public. */
    @Test
    @io.quarkus.test.security.TestSecurity(user = "buyer-1", roles = "BUYER")
    void sellerWhatsappRedirectsWithoutExposingTheNumber() {
        UUID id = UUID.randomUUID();
        when(listingContactService.sellerWhatsappUrl(org.mockito.ArgumentMatchers.eq(id), any(), any()))
                .thenReturn("https://wa.me/50688887777?text=Hola");
        given().redirects().follow(false).when().get("/listings/" + id + "/whatsapp").then().statusCode(302)
                .header("Location", "https://wa.me/50688887777?text=Hola")
                .header("Cache-Control", "no-store");
        // The portal asks for JSON (with its token) and opens the link itself.
        given().accept("application/json").when().get("/listings/" + id + "/whatsapp").then().statusCode(200)
                .body("url", org.hamcrest.Matchers.equalTo("https://wa.me/50688887777?text=Hola"));
    }

    /** M3: the seller's WhatsApp needs a session (the number must not be harvested anonymously). */
    @Test
    void sellerWhatsappNeedsASession() {
        given().redirects().follow(false).when().get("/listings/" + UUID.randomUUID() + "/whatsapp").then()
                .statusCode(401);
        org.mockito.Mockito.verify(listingContactService, org.mockito.Mockito.never())
                .sellerWhatsappUrl(any(), any(), any());
    }

    /** D3: the exit click of «Pedir verificación» is public and answers without content. */
    @Test
    void verifyClickIsCountedWithoutSession() {
        UUID id = UUID.randomUUID();
        given().when().post("/listings/" + id + "/verify-click").then().statusCode(204);
        org.mockito.Mockito.verify(listingContactService).record(org.mockito.ArgumentMatchers.eq(id),
                org.mockito.ArgumentMatchers.eq(ai.motoria.listing.domain.ContactChannel.VERIFY), any(), any());
    }

    @Test
    void onlyASellerSetsTheWhatsappOfAListing() {
        given().contentType("application/json").body("{\"whatsapp\":\"88887777\"}")
                .when().put("/listings/" + UUID.randomUUID() + "/contact-whatsapp").then().statusCode(401);
        org.mockito.Mockito.verify(listingContactService, org.mockito.Mockito.never()).updateContactWhatsapp(any(), any());
    }

    private ListingResponse listingResponse(ListingEquipmentResponse equipment) {
        return new ListingResponse(
                UUID.randomUUID(),
                ListingStatus.DRAFT,
                "Honda Civic",
                "Single owner",
                ListingCategory.CAR,
                UUID.randomUUID(),
                UUID.randomUUID(),
                BigDecimal.valueOf(21000),
                "CRC",
                BigDecimal.valueOf(20000),
                BigDecimal.valueOf(22000),
                2022,
                15000,
                "HONDA",
                "CIVIC",
                null,
                null,
                null,
                TrustLevel.NONE,
                false,
                null,
                equipment,
                null,
                List.of(),
                null,
                Instant.now(),
                Instant.now(),
                null,
                null,
                null,
                false,
                null,
                null,
                null, null,
                null, null, null, null, null, null, null, null, null, null, false, null);
    }
}
