package ai.motoria.catalog.integration;

import java.util.List;

/**
 * Port to the periodic update of the catalog from NHTSA vPIC (add-catalogo-vehiculos, design D3), the same source and
 * codes as the update task of OMNIA. NOT implemented: enabling it is an owner gate (task 0.3), because it calls an
 * external service and changes the catalog without an ADMIN. The only adapter is {@link NoVpicCatalogSource}, which
 * returns nothing; a real adapter would record each run in catalog.sync_run (V41) and only insert new rows.
 */
public interface VpicCatalogSourcePort {

    /** A model published by vPIC for a make (Model_ID, name and VehicleTypeName). */
    record VpicModel(String makeCode, String modelId, String name, String vehicleTypeName) {
    }

    /** Models of the make in the source; empty when the source is not enabled. */
    List<VpicModel> modelsOf(String makeCode, String makeSourceRef);

    /** Name of the source for the logs; "none" while no adapter is enabled. */
    String sourceName();
}
