package ai.motoria.financing.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.financing.domain.ReferenceRateCode;
import ai.motoria.financing.dto.ComparisonViews.ReferenceRateRequest;
import ai.motoria.financing.dto.ComparisonViews.ReferenceRateView;
import ai.motoria.financing.dto.ComparisonViews.TransferTariffRequest;
import ai.motoria.financing.dto.ComparisonViews.TransferTariffView;
import ai.motoria.financing.service.CreditComparisonService;
import ai.motoria.financing.service.TransferCostEstimator;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

/**
 * Backoffice of the credit comparison (add-comparador-credito D3, D4): the current reference rates (TBP, prime, SOFR)
 * that estimate the variable phase, and the versions of the transfer tariff. BACKOFFICE reads; ADMIN changes.
 */
@Path("/admin/financing")
@Produces(MediaType.APPLICATION_JSON)
public class ComparisonAdminResource {

    @Inject
    CreditComparisonService comparisonService;

    @Inject
    TransferCostEstimator transferCostEstimator;

    @GET
    @Path("/reference-rates")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public List<ReferenceRateView> referenceRates() {
        return comparisonService.referenceRates();
    }

    @Audited
    @PUT
    @Path("/reference-rates/{code}")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public ReferenceRateView saveReferenceRate(@PathParam("code") ReferenceRateCode code,
                                               @Valid @NotNull ReferenceRateRequest request) {
        return comparisonService.saveReferenceRate(code, request);
    }

    @GET
    @Path("/transfer-tariffs")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public List<TransferTariffView> transferTariffs() {
        return transferCostEstimator.versions();
    }

    @Audited
    @POST
    @Path("/transfer-tariffs")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("ADMIN")
    public TransferTariffView saveTransferTariff(@Valid @NotNull TransferTariffRequest request) {
        return transferCostEstimator.save(request);
    }
}
