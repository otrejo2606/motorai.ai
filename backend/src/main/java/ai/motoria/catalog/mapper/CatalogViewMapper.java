package ai.motoria.catalog.mapper;

import ai.motoria.catalog.domain.CatalogMake;
import ai.motoria.catalog.domain.CatalogModel;
import ai.motoria.catalog.domain.CatalogPending;
import ai.motoria.catalog.domain.CatalogVersion;
import ai.motoria.catalog.dto.CatalogViews;

import java.util.Arrays;
import java.util.List;

/**
 * Entity to response, without logic.
 */
public final class CatalogViewMapper {

    private CatalogViewMapper() {
    }

    public static CatalogViews.MakeView make(CatalogMake make) {
        List<String> types = Arrays.stream(make.getVehicleTypes().split(",")).map(String::trim)
                .filter(type -> !type.isEmpty()).toList();
        return new CatalogViews.MakeView(make.getCode(), make.getName(), make.getManufacturerCode(), types,
                make.getSource().name(), make.isActive());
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
