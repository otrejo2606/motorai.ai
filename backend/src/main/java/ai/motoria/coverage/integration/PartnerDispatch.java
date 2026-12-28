package ai.motoria.coverage.integration;

import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.VehicleInfo;

/**
 * Minimum data a partner receives for a request, only with the buyer's specific consent (design D8): the code, the
 * vehicle and how to reach the partner. Never the full identification number nor documents of the registered owner.
 */
public record PartnerDispatch(String code, CoverageProduct product, String partnerName, String partnerWhatsapp,
                              String partnerPortalUrl, VehicleInfo vehicle) {
}
