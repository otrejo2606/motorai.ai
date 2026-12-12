package ai.motoria.common.port;

/**
 * One make, model or version of the catalog as other modules see it (add-catalogo-vehiculos).
 *
 * @param code       canonical code (TOYOTA, TOYOTA.COROLLA, TOYOTA.COROLLA.2024.LE)
 * @param name       name to show; brand and model names are never translated
 * @param parentCode make of a model, model of a version; null for a make
 * @param yearFrom   first year of a version; null for makes and models
 * @param yearTo     last year of a version; null when still sold or not a version
 */
public record CatalogEntry(String code, String name, String parentCode, Integer yearFrom, Integer yearTo) {

    public static CatalogEntry of(String code, String name, String parentCode) {
        return new CatalogEntry(code, name, parentCode, null, null);
    }
}
