package ai.motoria.common.port;

/**
 * Codes resolved by the catalog; each level is null when it did not match (add-catalogo-vehiculos, design D4). A model
 * code always comes with its make code and a version code with its model code.
 */
public record CatalogMatch(String makeCode, String modelCode, String versionCode) {

    public static final CatalogMatch NONE = new CatalogMatch(null, null, null);

    public CatalogMatch {
        if ((modelCode != null && makeCode == null) || (versionCode != null && modelCode == null)) {
            throw new IllegalArgumentException("A model code needs its make code and a version code its model code");
        }
    }

    public boolean isEmpty() {
        return makeCode == null;
    }
}
