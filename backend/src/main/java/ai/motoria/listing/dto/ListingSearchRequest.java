package ai.motoria.listing.dto;

import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.QueryParam;

import java.util.List;

/**
 * Public search filters (design D9 of add-mvp-placa-publicacion, extended by add-busqueda-dinamica design D1). Only
 * PUBLISHED listings are searched. Every value arrives as text and is checked by {@code ListingSearchParser}, so an
 * unknown or invalid value gives a stable {@code LISTING_SEARCH_*} code instead of a generic error.
 * <p>
 * Multi-value parameters are repeated ({@code ?brand=Toyota&brand=Nissan}); the former single-value use of
 * {@code brand}, {@code model}, {@code province}, {@code fuel} and {@code transmission} keeps working. A {@code model}
 * value is {@code brand:model} (the model of that brand) or, as before, a model alone (any brand). {@code feature}
 * values must all be declared. Boolean parameters only filter when true.
 */
public class ListingSearchRequest {

    @QueryParam("brand")
    public List<String> brand;

    @QueryParam("model")
    public List<String> model;

    /** Catalog make codes (add-catalogo-vehiculos, design D6), for example {@code TOYOTA}. */
    @QueryParam("make")
    public List<String> make;

    /** Catalog model codes, for example {@code TOYOTA.COROLLA}. */
    @QueryParam("modelCode")
    public List<String> modelCode;

    /** Catalog version codes, for example {@code TOYOTA.COROLLA.2020.XEI}. */
    @QueryParam("version")
    public List<String> version;

    @QueryParam("province")
    public List<String> province;

    @QueryParam("fuel")
    public List<String> fuel;

    @QueryParam("transmission")
    public List<String> transmission;

    @QueryParam("drivetrain")
    public List<String> drivetrain;

    @QueryParam("bodyType")
    public List<String> bodyType;

    /** add-motos-cuadraciclos: CAR (also trucks and vans), MOTORCYCLE, ATV or RV (add-casas-rodantes); empty: all. */
    @QueryParam("category")
    public List<String> category;

    /** add-atajos-agencia-premium: true = only the «Gama alta» segment (add-gama-alta-coleccion, rules in the backoffice). */
    @QueryParam("premium")
    public String premium;

    /** add-atajos-agencia-premium: PRIVATE or DEALER; empty means any seller. */
    @QueryParam("sellerKind")
    public String sellerKind;

    /** add-atajos-agencia-premium: NEW (0 km) or USED; empty means both. */
    @QueryParam("stock")
    public String stock;

    @QueryParam("usage")
    public List<String> usage;

    @QueryParam("cargoBodyType")
    public List<String> cargoBodyType;

    @QueryParam("exteriorColor")
    public List<String> exteriorColor;

    @QueryParam("condition")
    public List<String> condition;

    @QueryParam("plateLastDigit")
    public List<String> plateLastDigit;

    @QueryParam("feature")
    public List<String> feature;

    /** CRC or USD: currency of minPrice and maxPrice (default from motoria.listing.default-currency). */
    @QueryParam("currency")
    public String currency;

    @QueryParam("minPrice")
    public String minPrice;

    @QueryParam("maxPrice")
    public String maxPrice;

    @QueryParam("yearFrom")
    public String yearFrom;

    @QueryParam("yearTo")
    public String yearTo;

    @QueryParam("minMileage")
    public String minMileage;

    @QueryParam("maxMileage")
    public String maxMileage;

    @QueryParam("minDisplacement")
    public String minDisplacement;

    @QueryParam("maxDisplacement")
    public String maxDisplacement;

    @QueryParam("minSeats")
    public String minSeats;

    @QueryParam("minCargoCapacityKg")
    public String minCargoCapacityKg;

    @QueryParam("taxPaid")
    public String taxPaid;

    @QueryParam("inspectionCurrent")
    public String inspectionCurrent;

    @QueryParam("singleOwner")
    public String singleOwner;

    @QueryParam("acceptsTradeIn")
    public String acceptsTradeIn;

    @QueryParam("negotiable")
    public String negotiable;

    /**
     * "Registro verificado" shortcut: trust level REGISTRY_VERIFIED (design D8 of add-busqueda-dinamica). Not the
     * inspection certification, which is the certification parameter below.
     */
    @QueryParam("certified")
    public String certified;

    /** «Traspaso con notario aliado incluido» (add-citas-y-compraventa). */
    @QueryParam("notarialTransfer")
    public String notarialTransfer;

    @QueryParam("trustLevel")
    public String trustLevel;

    /** Free text on brand, model and title. */
    @QueryParam("q")
    public String q;

    /**
     * Minimum level of a valid inspection certificate (add-inspeccion-ia-certificacion design D9): AI_INSPECTED,
     * PARTNER_INSPECTED or MOTORIA_CERTIFIED. A single value; checked by {@code ListingSearchParser}.
     */
    @QueryParam("certification")
    public String certification;

    /**
     * add-ubicacion-cercania: the buyer's point in decimal degrees, both or neither. The portal sends the reference
     * point of the buyer's canton or district; the API rounds it to about 1 km anyway (2 decimals).
     */
    @QueryParam("nearLat")
    public String nearLat;

    @QueryParam("nearLng")
    public String nearLng;

    /** «A menos de N km»: 10, 25, 50 or 100; only with nearLat and nearLng. */
    @QueryParam("radiusKm")
    public String radiusKm;

    @QueryParam("sort")
    @DefaultValue("RELEVANCE")
    public String sort;

    @QueryParam("page")
    @DefaultValue("0")
    public int page;

    @QueryParam("size")
    @DefaultValue("20")
    public int size;
}
