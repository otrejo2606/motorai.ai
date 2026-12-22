package ai.motoria.vehiclereport.integration;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;

import java.time.LocalDate;
import java.util.List;

/**
 * Demonstration provider (motoria.vehicle-report.vin.provider=demo): never calls out. It knows one EXAMPLE vehicle (the
 * sample VIN of the NHTSA documentation) with EXAMPLE recalls, all marked DEMO so they are never taken for a real
 * answer; any other VIN has no data. The demo seed stores its own DEMO rows in the cache for its fictitious vehicles.
 */
@ApplicationScoped
@Typed(DemoVinAdapter.class)
public class DemoVinAdapter implements VinDataProvider {

    public static final String PROVIDER = "DEMO";
    public static final String SAMPLE_VIN = "1HGCM82633A004352";

    @Override
    public String name() {
        return PROVIDER;
    }

    @Override
    public VinData lookup(String vin) {
        if (!SAMPLE_VIN.equals(vin)) {
            return VinData.noData();
        }
        VinData.Decoded decoded = new VinData.Decoded("HONDA", "Accord", 2003, "AMERICAN HONDA MOTOR CO., INC.",
                "PASSENGER CAR", "Coupe", "EX-V6", null, "UNITED STATES (USA)", "MARYSVILLE", "Gasoline", "3.0", "6",
                "J30A4", "Automatic", null, "2", null);
        List<VinData.Recall> recalls = List.of(
                new VinData.Recall("DEMO-0001", LocalDate.of(2019, 6, 3), "AIR BAGS: FRONTAL: DRIVER SIDE (DEMO)",
                        "DEMO: campaña de ejemplo sobre el inflador de la bolsa de aire del conductor. No es un dato "
                                + "real de la NHTSA.",
                        "DEMO: consecuencia de ejemplo.", "DEMO: el fabricante reemplaza la pieza sin costo.",
                        "Fabricante de ejemplo (DEMO)", false, false));
        return new VinData(VinData.DecodeOutcome.DECODED, decoded, VinData.RecallsOutcome.FOUND, recalls);
    }
}
