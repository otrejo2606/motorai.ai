package ai.motoria.catalog.mapper;

import ai.motoria.catalog.domain.CatalogMake;
import ai.motoria.catalog.domain.CatalogModel;
import ai.motoria.catalog.domain.CatalogPending;
import ai.motoria.catalog.domain.CatalogVersion;
import ai.motoria.catalog.dto.CatalogViews;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Entity to response, without logic.
 */
public final class CatalogViewMapper {

    private CatalogViewMapper() {
    }

    /** Make without its logo (VIN suggestions). */
    public static CatalogViews.MakeView make(CatalogMake make) {
        return make(make, null, false);
    }

    /**
     * Make with its logo (add-logos-marcas). The public view carries the logo only while it is enabled and never says
     * whether a withdrawn one exists; the ADMIN view carries every file and the switch.
     *
     * @param publicUrl public URL of a key of the public bucket; null or a null answer leaves the logo out
     */
    public static CatalogViews.MakeView make(CatalogMake make, Function<String, String> publicUrl, boolean admin) {
        List<String> types = Arrays.stream(make.getVehicleTypes().split(",")).map(String::trim)
                .filter(type -> !type.isEmpty()).toList();
        boolean shown = make.hasLogo() && (admin || make.isLogoEnabled());
        String url = shown && publicUrl != null ? publicUrl.apply(make.getLogoKey()) : null;
        String type = url == null ? null : logoType(make.getLogoContentType());
        return new CatalogViews.MakeView(make.getCode(), make.getName(), make.getManufacturerCode(), types,
                make.getSource().name(), make.isActive(), url, type, admin ? make.isLogoEnabled() : null);
    }

    static String logoType(String contentType) {
        if (contentType == null) {
            return null;
        }
        return switch (contentType.toLowerCase(Locale.ROOT)) {
            case "image/svg+xml" -> "SVG";
            case "image/png" -> "PNG";
            case "image/webp" -> "WEBP";
            default -> null;
        };
    }

    public static CatalogViews.ModelView model(CatalogModel model) {
        return new CatalogViews.ModelView(model.getCode(), model.getMakeCode(), model.getName(),
                model.getVehicleType().name(), model.getSource().name(), model.isActive());
    }

    public static CatalogViews.VersionView version(CatalogVersion version) {
        return new CatalogViews.VersionView(version.getCode(), version.getModelCode(), version.getName(),
                version.getYearFrom(), version.getYearTo(), version.getBodyType(), version.getFuelType(),
                version.getDisplacementCc(), version.getDriveType(), version.getTransmission(), version.getDoors(),
                version.getSource().name(), version.isActive());
    }

    public static CatalogViews.PendingView pending(CatalogPending pending, long listingCount) {
        return new CatalogViews.PendingView(pending.getId(), pending.getLevel().name(), pending.getProposedCode(),
                pending.getParentCode(), pending.getRawText(), pending.getModelYear(), pending.getOrigin().name(),
                pending.getSuggestedCode(), pending.getStatus().name(), pending.getResolvedCode(),
                pending.getDecidedBy(), pending.getDecidedAt(), pending.getDecisionNote(), listingCount,
                pending.getCreatedAt());
    }
}
