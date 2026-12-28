package ai.motoria.parts.domain;

import ai.motoria.common.domain.TireSize;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Products for the tests of the marketplace (add-marketplace-accesorios). */
public final class PartsTestData {

    private PartsTestData() {
    }

    public static OfferData tire(UUID brandId, int price, boolean install, TireUsage usage, String province,
                                 Integer warranty) {
        return new OfferData("llantas", ProductCondition.NEW, brandId, "Primacy SUV+", null,
                TireSpec.of(new TireSize(225, 55, 18), 98, "V", usage, 2026, 2026), Map.of(), true, List.of(),
                List.of(), warranty, BigDecimal.valueOf(price), 20, install, true, false, BigDecimal.valueOf(2500),
                BigDecimal.valueOf(5000), null, province, "Escazú", null);
    }

    public static PartOffer offer(UUID storeId, UUID brandId, int price, boolean install) {
        return PartOffer.create(storeId, tire(brandId, price, install, TireUsage.HT, "San José", 60));
    }

    /** A product of another category, universal or compatible with some vehicles. */
    public static OfferData product(String category, ProductCondition condition, UUID brandId, int price,
                                    boolean universal, List<VehicleFit> fits, Map<String, String> attributes) {
        return new OfferData(category, condition, brandId, "Línea de prueba", null, null, attributes, universal, fits,
                List.of(), condition == ProductCondition.REFURBISHED ? 6 : null, BigDecimal.valueOf(price), 10, false,
                true, true, null, null, BigDecimal.valueOf(3000), "SAN_JOSE", "Escazú", null);
    }

    public static PartOffer item(UUID storeId, String category, int price, boolean universal, List<VehicleFit> fits) {
        return PartOffer.create(storeId, product(category, ProductCondition.NEW, UUID.randomUUID(), price, universal,
                fits, Map.of()));
    }
}
