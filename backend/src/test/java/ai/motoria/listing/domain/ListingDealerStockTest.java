package ai.motoria.listing.domain;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.exception.ListingErrorCodes;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** add-atajos-agencia-premium: dealer listings marked new (0 km) or used. */
class ListingDealerStockTest {

    private static Listing listing(int mileage) {
        return Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, null, null,
                BigDecimal.valueOf(25_000_000), "CRC", mileage);
    }

    @Test
    void aNewListingIsPrivateAndUsed() {
        Listing listing = listing(50_000);
        assertEquals(SellerKind.PRIVATE, listing.getSellerKind());
        assertEquals(VehicleStock.USED, listing.getStock());
    }

    @Test
    void aDealerMarksAZeroKilometreVehicleAsNew() {
        Listing listing = listing(15);
        listing.markSoldByDealer();
        listing.markStock(VehicleStock.NEW);
        assertEquals(SellerKind.DEALER, listing.getSellerKind());
        assertEquals(VehicleStock.NEW, listing.getStock());
        listing.markStock(null);
        assertEquals(VehicleStock.NEW, listing.getStock(), "null keeps the mark");
        listing.markStock(VehicleStock.USED);
        assertEquals(VehicleStock.USED, listing.getStock());
    }

    @Test
    void aPrivateSellerCannotPublishANewVehicle() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class,
                () -> listing(0).markStock(VehicleStock.NEW));
        assertEquals(ListingErrorCodes.LISTING_NEW_REQUIRES_DEALER, error.getCode());
    }

    @Test
    void aNewVehicleHasAtMostOneThousandKilometres() {
        Listing listing = listing(VehicleStock.NEW_MAX_MILEAGE_KM + 1);
        listing.markSoldByDealer();
        InvalidRequestException error = assertThrows(InvalidRequestException.class,
                () -> listing.markStock(VehicleStock.NEW));
        assertEquals(ListingErrorCodes.LISTING_NEW_MILEAGE_TOO_HIGH, error.getCode());
    }
}
