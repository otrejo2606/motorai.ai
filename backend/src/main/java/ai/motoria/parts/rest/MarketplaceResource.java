package ai.motoria.parts.rest;

import ai.motoria.common.domain.TireSize;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.parts.dto.FitViews;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.service.BrandService;
import ai.motoria.parts.service.CatalogService;
import ai.motoria.parts.service.CategoryService;
import ai.motoria.parts.service.ProductQuery;
import ai.motoria.parts.service.StoreService;
import ai.motoria.parts.service.VehicleFitService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Public side of «Accesorios y repuestos» (add-marketplace-accesorios): front page, categories, brands, tire sizes,
 * the product search with filters and counts, a product, the context of the buyer and the application of a store.
 */
@Path("/parts")
@Produces(MediaType.APPLICATION_JSON)
public class MarketplaceResource {

    @Inject
    CatalogService catalogService;

    @Inject
    CategoryService categoryService;

    @Inject
    BrandService brandService;

    @Inject
    StoreService storeService;

    @Inject
    VehicleFitService fitService;

    @GET
    @Path("/home")
    @PermitAll
    public PartsViews.Home home() {
        return catalogService.home();
    }

    @GET
    @Path("/categories")
    @PermitAll
    public List<PartsViews.Category> categories() {
        return categoryService.listPublic();
    }

    @GET
    @Path("/brands")
    @PermitAll
    public List<PartsViews.Brand> brands() {
        return brandService.active();
    }

    @GET
    @Path("/tires/sizes")
    @PermitAll
    public PartsViews.SizeOptions sizes() {
        return catalogService.sizes();
    }

    @GET
    @Path("/products")
    @PermitAll
    public PartsViews.Search search(@QueryParam("category") String category,
                                    @QueryParam("q") String text,
                                    @QueryParam("size") String size,
                                    @QueryParam("car") UUID carId,
                                    @QueryParam("make") String make,
                                    @QueryParam("model") String model,
                                    @QueryParam("year") Integer year,
                                    @QueryParam("compatible") @DefaultValue("false") boolean compatibleOnly,
                                    @QueryParam("brand") List<String> brands,
                                    @QueryParam("condition") List<String> conditions,
                                    @QueryParam("usage") List<String> usages,
                                    @QueryParam("delivery") List<String> deliveries,
                                    @QueryParam("province") List<String> provinces,
                                    @QueryParam("warranty") @DefaultValue("false") boolean warranty,
                                    @QueryParam("attr") List<String> attributes,
                                    @QueryParam("priceMin") BigDecimal priceMin,
                                    @QueryParam("priceMax") BigDecimal priceMax,
                                    @QueryParam("sort") ProductQuery.Sort sort,
                                    @QueryParam("page") @DefaultValue("0") int page,
                                    @QueryParam("pageSize") @DefaultValue("24") int pageSize) {
        TireSize parsed = null;
        if (size != null && !size.isBlank()) {
            parsed = TireSize.parse(size).orElseThrow(() -> new InvalidRequestException(
                    PartsErrorCodes.PARTS_SIZE_INVALID, "The size must look like 225/55R18"));
        }
        if (text != null && text.length() > 100) {
            text = text.substring(0, 100);
        }
        return catalogService.search(new ProductQuery(category == null || category.isBlank() ? null : category,
                text, parsed, carId, blank(make), blank(model), year, compatibleOnly, set(brands), set(conditions),
                set(usages), set(deliveries), set(provinces), warranty, attributes(attributes), priceMin, priceMax,
                sort, page, pageSize));
    }

    @GET
    @Path("/products/{id}")
    @PermitAll
    public PartsViews.Offer product(@PathParam("id") UUID id, @QueryParam("car") UUID carId) {
        return catalogService.offer(id, carId);
    }

    /** Cars of «Mi Garaje» (signed in) and the listing the buyer comes from, with size and TIVE warnings. */
    @GET
    @Path("/context")
    @PermitAll
    public PartsViews.Context context(@QueryParam("listingId") UUID listingId) {
        return catalogService.context(listingId);
    }

    /**
     * «Accesorios para su carro» (add-accesorios-compatibles) for a published listing or for make/model/year written
     * by hand. A car of «Mi Garaje» goes through {@code /me/parts/for-vehicle/{carId}} (owner only).
     */
    @GET
    @Path("/for-vehicle")
    @PermitAll
    public FitViews.ForVehicle forVehicle(@QueryParam("listingId") UUID listingId,
                                          @QueryParam("make") String make,
                                          @QueryParam("model") String model,
                                          @QueryParam("year") Integer year,
                                          @QueryParam("drivetrain") String drivetrain,
                                          @QueryParam("bodyType") String bodyType,
                                          @QueryParam("tireSize") String tireSize,
                                          @QueryParam("section") String section,
                                          @QueryParam("page") @DefaultValue("0") int page,
                                          @QueryParam("size") @DefaultValue("8") int pageSize) {
        VehicleFitService.Paging paging = new VehicleFitService.Paging(section, page, pageSize);
        if (listingId != null) {
            return fitService.forListing(listingId, paging);
        }
        if (make == null || make.isBlank()) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_VEHICLE_INVALID, "A listing or a make is needed",
                    List.of("make"));
        }
        return fitService.forManual(new VehicleFitService.Manual(make, model, year, drivetrain, bodyType, tireSize),
                paging);
    }

    @POST
    @Path("/stores")
    @Authenticated
    @Consumes(MediaType.APPLICATION_JSON)
    public PartsViews.Store apply(@Valid @NotNull PartsRequests.StoreProfile request) {
        return storeService.apply(request);
    }

    @GET
    @Path("/stores/mine")
    @Authenticated
    public List<PartsViews.Store> mine() {
        return storeService.mine();
    }

    private static String blank(String value) {
        return value == null || value.isBlank() || value.length() > 160 ? null : value.strip();
    }

    static Set<String> set(List<String> values) {
        Set<String> result = new HashSet<>();
        if (values != null) {
            for (String value : values) {
                for (String part : value.split(",")) {
                    if (!part.isBlank() && part.length() <= 60) {
                        result.add(part.strip());
                    }
                }
            }
        }
        return result;
    }

    /** «key:value» pairs (repeated or comma separated) by key. */
    static Map<String, Set<String>> attributes(List<String> values) {
        Map<String, Set<String>> result = new HashMap<>();
        for (String pair : set(values)) {
            int colon = pair.indexOf(':');
            if (colon > 0 && colon < pair.length() - 1 && result.size() < 20) {
                result.computeIfAbsent(pair.substring(0, colon), key -> new HashSet<>()).add(pair.substring(colon + 1));
            }
        }
        return result;
    }
}
