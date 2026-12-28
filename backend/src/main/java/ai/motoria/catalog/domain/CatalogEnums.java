package ai.motoria.catalog.domain;

/**
 * Closed lists of the catalog (add-catalogo-vehiculos, V41). The codes are the ones of the CHECK constraints and are
 * shown translated in the UI (i18nCoverage.ts guards that every code has its text).
 */
public final class CatalogEnums {

    private CatalogEnums() {
    }

    /** Origin of a catalog row: the NHTSA vPIC load of V42 or an entry created in Motoria by an ADMIN. */
    public enum Source {
        NHTSA_VPIC,
        MOTORIA
    }

    /** Canonical vehicle types, the codes of OMNIA. */
    public enum VehicleType {
        AUTOMOVIL,
        MOTOCICLETA,
        CAMION,
        AUTOBUS,
        ESPECIAL
    }

    /** Level of a pending name. */
    public enum PendingLevel {
        MAKE,
        MODEL,
        VERSION
    }

    /** Decision of the ADMIN on a pending name. */
    public enum PendingStatus {
        PENDING,
        APPROVED,
        MAPPED,
        REJECTED
    }

    /** Who sent the name that did not match: the vehicle registry (Credid) or the seller. */
    public enum PendingOrigin {
        REGISTRY,
        SELLER
    }
}
