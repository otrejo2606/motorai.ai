package ai.motoria.catalog.exception;

/**
 * Stable error codes of the catalog module (add-catalogo-vehiculos). Every code has its text in es.ts and en.ts.
 */
public final class CatalogErrorCodes {

    public static final String CATALOG_MAKE_NOT_FOUND = "CATALOG_MAKE_NOT_FOUND";
    public static final String CATALOG_MODEL_NOT_FOUND = "CATALOG_MODEL_NOT_FOUND";
    public static final String CATALOG_VERSION_NOT_FOUND = "CATALOG_VERSION_NOT_FOUND";
    public static final String CATALOG_PENDING_NOT_FOUND = "CATALOG_PENDING_NOT_FOUND";
    public static final String CATALOG_ENTRY_INVALID = "CATALOG_ENTRY_INVALID";
    public static final String CATALOG_CODE_TAKEN = "CATALOG_CODE_TAKEN";
    public static final String CATALOG_SELECTION_INVALID = "CATALOG_SELECTION_INVALID";
    public static final String CATALOG_CSV_INVALID = "CATALOG_CSV_INVALID";
    public static final String CATALOG_PENDING_DECIDED = "CATALOG_PENDING_DECIDED";
    public static final String CATALOG_DECISION_INVALID = "CATALOG_DECISION_INVALID";
    public static final String CATALOG_VIN_INVALID = "CATALOG_VIN_INVALID";
    /** add-lectura-obd: a row of the trouble code import is invalid (details "row N: problem"). */
    public static final String CATALOG_DTC_IMPORT_INVALID = "CATALOG_DTC_IMPORT_INVALID";
    public static final String CATALOG_DTC_NOT_FOUND = "CATALOG_DTC_NOT_FOUND";
    public static final String CATALOG_DTC_INVALID = "CATALOG_DTC_INVALID";

    /** add-logos-marcas: the logo file is not an acceptable SVG, PNG or WEBP (type, size or active content). */
    public static final String CATALOG_LOGO_INVALID = "CATALOG_LOGO_INVALID";
    /** add-logos-marcas: the make has no logo to show. */
    public static final String CATALOG_LOGO_MISSING = "CATALOG_LOGO_MISSING";

    private CatalogErrorCodes() {
    }
}
