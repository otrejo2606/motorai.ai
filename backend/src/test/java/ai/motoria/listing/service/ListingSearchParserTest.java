package ai.motoria.listing.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.Drivetrain;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.ListingSort;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.VehicleCondition;
import ai.motoria.listing.domain.VehicleFeature;
import ai.motoria.listing.dto.ListingSearchRequest;
import ai.motoria.listing.exception.ListingErrorCodes;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validation of the public search filters (add-busqueda-dinamica, design D1): multi-value lists, stable codes for
 * unknown and invalid values, list limits and inverted ranges.
 */
class ListingSearchParserTest {

    @Test
    void anEmptyRequestShouldGiveNoFilter() {
        ListingFilter filter = ListingSearchParser.parse(new ListingSearchRequest(), "CRC");

        assertEquals(ListingFilter.none().brands(), filter.brands());
        assertFalse(filter.hasBrandOrModel());
        assertFalse(filter.hasPriceRange());
        assertEquals("CRC", filter.currency());
        assertTrue(filter.features().isEmpty());
        assertFalse(filter.taxPaid());
    }

    @Test
    void repeatedValuesShouldBecomeDistinctSortedLists() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.brand = List.of("Toyota", " nissan ", "TOYOTA", "");
        request.fuel = List.of("DIESEL", "GASOLINE", "DIESEL");
        request.province = List.of("LIMON", "SAN_JOSE");
        request.drivetrain = List.of("FOUR_WD");
        request.condition = List.of("GOOD", "EXCELLENT");
        request.plateLastDigit = List.of("7", "0", "7");
        request.feature = List.of("SUNROOF", "AIR_CONDITIONING");

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");

        assertEquals(List.of("nissan", "toyota"), filter.brands());
        assertEquals(List.of(Fuel.GASOLINE, Fuel.DIESEL), filter.fuels());
        assertEquals(List.of(Province.SAN_JOSE, Province.LIMON), filter.provinces());
        assertEquals(List.of(Drivetrain.FOUR_WD), filter.drivetrains());
        assertEquals(List.of(VehicleCondition.EXCELLENT, VehicleCondition.GOOD), filter.conditions());
        assertEquals(List.of(0, 7), filter.plateLastDigits());
        assertEquals(List.of(VehicleFeature.AIR_CONDITIONING, VehicleFeature.SUNROOF), filter.features());
    }

    @Test
    void modelsShouldBePairsWithTheirBrandOrLooseModels() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.brand = List.of("Toyota", "Nissan");
        request.model = List.of("Toyota:Hilux", "Toyota: RAV4 ", "Corolla");

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");

        // Toyota was chosen through its models: it only matches with them. Nissan stays with every model.
        assertEquals(List.of("nissan"), filter.brands());
        assertEquals(List.of("toyota:hilux", "toyota:rav4"), filter.brandModels());
        assertEquals(List.of("corolla"), filter.looseModels());
        assertEquals(List.of("nissan", "toyota"), filter.selectedBrands());
    }

    @Test
    void aModelPairWithoutBrandOrModelShouldBeInvalid() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.model = List.of(":Hilux");

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingSearchParser.parse(request, "CRC"));

        assertEquals(ListingErrorCodes.LISTING_SEARCH_VALUE_INVALID, exception.getCode());
        assertEquals(400, exception.getStatus());
    }

    @Test
    void unknownCatalogValuesShouldGiveTheStableCodeWithTheParameter() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.fuel = List.of("DIESEL", "STEAM");

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingSearchParser.parse(request, "CRC"));

        assertEquals(ListingErrorCodes.LISTING_SEARCH_VALUE_UNKNOWN, exception.getCode());
        assertEquals(List.of("fuel=STEAM"), exception.getDetails());
    }

    @Test
    void unknownFeaturesDigitsCurrencyAndSortShouldBeRejected() {
        assertUnknown(request -> request.feature = List.of("WARP_DRIVE"), "feature=WARP_DRIVE");
        assertUnknown(request -> request.plateLastDigit = List.of("12"), "plateLastDigit=12");
        assertUnknown(request -> request.currency = "EUR", "currency=EUR");
        assertUnknown(request -> request.trustLevel = "GOLD", "trustLevel=GOLD");
        assertUnknown(request -> request.certification = "PLATINUM", "certification=PLATINUM");
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingSearchParser.sort("CHEAPEST"));
        assertEquals(ListingErrorCodes.LISTING_SEARCH_VALUE_UNKNOWN, exception.getCode());
    }

    @Test
    void invalidNumbersBooleansAndTextShouldGiveTheInvalidCode() {
        assertInvalid(request -> request.minPrice = "cheap");
        assertInvalid(request -> request.minPrice = "-5");
        assertInvalid(request -> request.yearFrom = "20x0");
        assertInvalid(request -> request.maxMileage = "-1");
        assertInvalid(request -> request.minSeats = "123456789");
        assertInvalid(request -> request.taxPaid = "yes");
        assertInvalid(request -> request.q = "x".repeat(81));
        assertInvalid(request -> request.brand = List.of("x".repeat(81)));
    }

    @Test
    void tooManyValuesShouldBeRejectedWithTheParameterName() {
        ListingSearchRequest request = new ListingSearchRequest();
        List<String> brands = new ArrayList<>();
        for (int index = 0; index <= ListingSearchParser.MAX_BRANDS; index++) {
            brands.add("Brand" + index);
        }
        request.brand = brands;

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingSearchParser.parse(request, "CRC"));

        assertEquals(ListingErrorCodes.LISTING_SEARCH_TOO_MANY_VALUES, exception.getCode());
        assertEquals(List.of("brand"), exception.getDetails());

        ListingSearchRequest repeated = new ListingSearchRequest();
        repeated.province = new ArrayList<>(Collections.nCopies(500, "SAN_JOSE"));
        assertEquals(List.of(Province.SAN_JOSE), ListingSearchParser.parse(repeated, "CRC").provinces());
    }

    @Test
    void invertedRangesShouldBeRejectedWithTheirNames() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.minPrice = "9000000";
        request.maxPrice = "5000000";
        request.yearFrom = "2020";
        request.yearTo = "2015";
        request.minMileage = "1000";
        request.maxMileage = "2000";

        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingSearchParser.parse(request, "CRC"));

        assertEquals(ListingErrorCodes.LISTING_SEARCH_RANGE_INVALID, exception.getCode());
        assertEquals(List.of("price", "year"), exception.getDetails());
    }

    @Test
    void rangesBooleansAndCurrencyShouldBeRead() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.currency = "USD";
        request.minPrice = "15000";
        request.maxPrice = "30000.50";
        request.yearFrom = "2018";
        request.maxMileage = "80000";
        request.minDisplacement = "2000";
        request.minSeats = "7";
        request.minCargoCapacityKg = "1000";
        request.taxPaid = "true";
        request.inspectionCurrent = "TRUE";
        request.singleOwner = "true";
        request.acceptsTradeIn = "true";
        request.negotiable = "false";
        request.certified = "true";

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");

        assertEquals("USD", filter.currency());
        assertEquals(new BigDecimal("15000"), filter.minPrice());
        assertEquals(new BigDecimal("30000.50"), filter.maxPrice());
        assertEquals(2018, filter.yearFrom());
        assertNull(filter.yearTo());
        assertEquals(80000, filter.maxMileage());
        assertEquals(2000, filter.minDisplacement());
        assertEquals(7, filter.minSeats());
        assertEquals(1000, filter.minCargoCapacityKg());
        assertTrue(filter.taxPaid());
        assertTrue(filter.inspectionCurrent());
        assertTrue(filter.singleOwner());
        assertTrue(filter.acceptsTradeIn());
        assertFalse(filter.negotiable());
        assertTrue(filter.certified());
        assertNull(filter.certification());
    }

    @Test
    void theCertificationLevelShouldBeReadAsASingleValue() {
        ListingSearchRequest request = new ListingSearchRequest();
        request.certification = " PARTNER_INSPECTED ";

        ListingFilter filter = ListingSearchParser.parse(request, "CRC");

        assertEquals(CertificationLevel.PARTNER_INSPECTED, filter.certification());
        assertFalse(filter.certified());
    }

    @Test
    void theFreeTextShouldBeFoldedWithoutWildcards() {
        assertEquals(List.of("toyota", "camion"), ListingSearchParser.textTokens("  Toyota   CAMIÓN "));
        assertEquals(List.of("hilux", "4x4"), ListingSearchParser.textTokens("hilux%_ 4x4 hilux"));
        assertEquals(List.of("a", "b", "c", "d", "e"), ListingSearchParser.textTokens("a b c d e f g"));
        assertEquals(List.of(), ListingSearchParser.textTokens("  "));
        assertEquals("pena nino", ListingSearchParser.fold("Peña Niño"));
    }

    @Test
    void sortPageAndSizeShouldHaveSafeDefaults() {
        assertEquals(ListingSort.RELEVANCE, ListingSearchParser.sort(null));
        assertEquals(ListingSort.MILEAGE_ASC, ListingSearchParser.sort("MILEAGE_ASC"));
        assertEquals(0, ListingSearchParser.page(-3));
        assertEquals(1, ListingSearchParser.size(0));
        assertEquals(ListingSearchParser.MAX_PAGE_SIZE, ListingSearchParser.size(500));
    }

    private static void assertUnknown(java.util.function.Consumer<ListingSearchRequest> change, String detail) {
        ListingSearchRequest request = new ListingSearchRequest();
        change.accept(request);
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingSearchParser.parse(request, "CRC"));
        assertEquals(ListingErrorCodes.LISTING_SEARCH_VALUE_UNKNOWN, exception.getCode());
        assertEquals(List.of(detail), exception.getDetails());
    }

    private static void assertInvalid(java.util.function.Consumer<ListingSearchRequest> change) {
        ListingSearchRequest request = new ListingSearchRequest();
        change.accept(request);
        InvalidRequestException exception = assertThrows(InvalidRequestException.class,
                () -> ListingSearchParser.parse(request, "CRC"));
        assertEquals(ListingErrorCodes.LISTING_SEARCH_VALUE_INVALID, exception.getCode());
    }
}
