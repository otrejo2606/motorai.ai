package ai.motoria.carservice.domain;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Services for the tests of add-servicios-carro. */
public final class CarServiceTestData {

    private CarServiceTestData() {
    }

    public static Map<VehicleSize, BigDecimal> prices(long compact, long sedan, long suv, long large, long van) {
        Map<VehicleSize, BigDecimal> prices = new EnumMap<>(VehicleSize.class);
        prices.put(VehicleSize.COMPACT, BigDecimal.valueOf(compact));
        prices.put(VehicleSize.SEDAN, BigDecimal.valueOf(sedan));
        prices.put(VehicleSize.SUV, BigDecimal.valueOf(suv));
        prices.put(VehicleSize.LARGE, BigDecimal.valueOf(large));
        prices.put(VehicleSize.VAN, BigDecimal.valueOf(van));
        return prices;
    }

    public static CarService.Data data(ServiceCategory category, Map<VehicleSize, BigDecimal> prices) {
        return new CarService.Data(category, "Detailing antes de las fotos", "Listo para fotos",
                List.of("Lavado", "Aspirado"), "Repaso sin costo", 180, prices, false, null, List.of(), List.of(),
                List.of(), 10);
    }

    public static CarService detailing(UUID partnerId) {
        return CarService.create(partnerId, data(ServiceCategory.DETAILING, prices(35000, 40000, 48000, 55000, 62000)));
    }

    public static CarService mobileWash(UUID partnerId) {
        return CarService.create(partnerId, new CarService.Data(ServiceCategory.DETAILING, "Lavado premium", null,
                List.of(), null, 90, prices(18000, 22000, 26000, 30000, 34000), true, new BigDecimal("8000"),
                List.of(), List.of(), List.of(), 10));
    }

    public static CarService bodyPaint(UUID partnerId) {
        return CarService.create(partnerId, new CarService.Data(ServiceCategory.BODY_PAINT, "Latonería y pintura",
                null, List.of(), null, 1440, Map.of(), false, null, List.of(), List.of(), List.of(), 10));
    }

    public static CarService wrap(UUID partnerId) {
        return CarService.create(partnerId, new CarService.Data(ServiceCategory.WRAP, "Wrap completo", null,
                List.of(), null, 4320, Map.of(), false, null, List.of(new CarService.Color("#1F4E5F", "Azul petróleo")),
                List.of(WrapFinish.GLOSS, WrapFinish.MATTE), List.of(), 10));
    }

    public static CarService installation(UUID partnerId) {
        return CarService.create(partnerId, new CarService.Data(ServiceCategory.INSTALLATION, "Instalación 4x4", null,
                List.of(), null, 240, prices(45000, 45000, 55000, 60000, 60000), false, null, List.of(), List.of(),
                List.of("off-road", "llantas"), 10));
    }
}
