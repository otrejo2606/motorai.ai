package ai.motoria.parts.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.CatalogEntry;
import ai.motoria.common.port.CatalogPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.Roles;
import ai.motoria.parts.domain.PartCategory;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.ProductCondition;
import ai.motoria.parts.domain.VehicleFit;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.repository.PartCategoryRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Categories of the marketplace (add-marketplace-accesorios), managed from the backoffice: names es/en, icon, order,
 * active, parent, allowed conditions, default commission, installation, tire size, TIVE words and attribute schema.
 * Also resolves the names of the vehicle catalog codes a product is compatible with.
 */
@ApplicationScoped
public class CategoryService {

    @Inject
    PartCategoryRepository categories;

    @Inject
    PartOfferRepository offers;

    @Inject
    CatalogPort catalogPort;

    @Inject
    PartsSettings settings;

    @Inject
    CurrentUser currentUser;

    public CategoryDirectory directory() {
        return new CategoryDirectory(categories.ordered());
    }

    /** Active categories (portal) or every one (backoffice), with their active products. */
    @Transactional
    public List<PartsViews.Category> list(boolean includeInactive) {
        CategoryDirectory directory = directory();
        Map<String, Long> counts = new HashMap<>();
        offers.countActiveByCategory().forEach(row -> counts.put((String) row[0], ((Number) row[1]).longValue()));
        return directory.all().stream().filter(category -> includeInactive || category.isActive())
                .map(category -> PartsViewMapper.category(category, directory.rules(category.getCode()).orElseThrow(),
                        settings.defaultCommissionPct(), directory.withChildren(category.getCode()).stream()
                                .mapToLong(code -> counts.getOrDefault(code, 0L)).sum()))
                .toList();
    }

    /** Active categories for the public marketplace: without the commission of Motoria. */
    @Transactional
    public List<PartsViews.Category> listPublic() {
        return list(false).stream().map(PartsViews.Category::withoutCommission).toList();
    }

    @Transactional
    @Audited
    public PartsViews.Category create(PartsRequests.SaveCategory request) {
        if (request.code() == null || !PartCategory.CODE.matcher(request.code()).matches()) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_CATEGORY_INVALID, "code", List.of("code"));
        }
        if (categories.byCode(request.code()).isPresent()) {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_CATEGORY_DUPLICATE, "The code is taken");
        }
        requireParent(request.parentCode(), request.code());
        requireAdminForCommission(null, request.commissionPct());
        PartCategory category;
        try {
            category = PartCategory.create(request.code(), data(request));
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
        categories.persist(category);
        return view(category.getCode());
    }

    @Transactional
    @Audited
    public PartsViews.Category update(UUID id, PartsRequests.SaveCategory request) {
        PartCategory category = categories.findById(id);
        if (category == null) {
            throw new NotFoundException(PartsErrorCodes.PARTS_CATEGORY_NOT_FOUND, "Category not found");
        }
        requireParent(request.parentCode(), category.getCode());
        requireAdminForCommission(category.getCommissionPct(), request.commissionPct());
        try {
            category.update(data(request));
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
        return view(category.getCode());
    }

    /** A category commission is a money term with every store: only ADMIN sets or changes it. */
    void requireAdminForCommission(BigDecimal current, BigDecimal requested) {
        boolean same = current == null ? requested == null : requested != null && current.compareTo(requested) == 0;
        if (!same && !currentUser.hasRole(Roles.ADMIN)) {
            throw new ForbiddenOperationException(PartsErrorCodes.PARTS_COMMISSION_ADMIN_ONLY,
                    "Only an administrator changes a commission");
        }
    }

    private PartsViews.Category view(String code) {
        return list(true).stream().filter(category -> category.code().equals(code)).findFirst().orElseThrow();
    }

    /** The parent must exist, be top-level (two levels) and not be the category itself. */
    private void requireParent(String parentCode, String code) {
        if (parentCode == null || parentCode.isBlank()) {
            return;
        }
        PartCategory parent = categories.byCode(parentCode).orElseThrow(() -> new InvalidRequestException(
                PartsErrorCodes.PARTS_CATEGORY_INVALID, "parentCode", List.of("parentCode")));
        if (parent.getParentCode() != null || parent.getCode().equals(code)
                || categories.count("parentCode", code) > 0) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_CATEGORY_INVALID, "parentCode",
                    List.of("parentCode"));
        }
    }

    private static PartCategory.Data data(PartsRequests.SaveCategory request) {
        return new PartCategory.Data(request.parentCode(), request.nameEs(), request.nameEn(), request.icon(),
                request.sortOrder(), request.active(), request.installable(), request.tireSizing(),
                request.conditions().stream().map(ProductCondition::name).toList(), request.commissionPct(),
                request.attributes(), request.tiveMatch());
    }

    private static InvalidRequestException invalid(IllegalArgumentException exception) {
        return new InvalidRequestException(PartsErrorCodes.PARTS_CATEGORY_INVALID, exception.getMessage(),
                List.of(exception.getMessage()));
    }

    /** Names of the catalog codes the products are compatible with (make and model). */
    public Map<String, String> catalogNames(Collection<PartOffer> products) {
        Set<String> codes = new LinkedHashSet<>();
        products.forEach(offer -> offer.getCompat().forEach(fit -> {
            codes.add(fit.make());
            if (fit.model() != null) {
                codes.add(fit.model());
            }
        }));
        return names(codes);
    }

    public Map<String, String> names(Collection<String> codes) {
        Map<String, String> names = new HashMap<>();
        if (codes.isEmpty()) {
            return names;
        }
        catalogPort.describe(codes).forEach(entry -> names.put(entry.code(), entry.name()));
        return names;
    }

    /** Checks that every make and model of a compatibility list exists in the vehicle catalog. */
    public void requireKnown(List<VehicleFit> fits) {
        Set<String> codes = new LinkedHashSet<>();
        fits.forEach(fit -> {
            codes.add(fit.make());
            if (fit.model() != null) {
                codes.add(fit.model());
            }
        });
        if (codes.isEmpty()) {
            return;
        }
        Set<String> known = new LinkedHashSet<>();
        catalogPort.describe(codes).stream().map(CatalogEntry::code).forEach(known::add);
        if (!known.containsAll(codes)) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_COMPAT_INVALID, "Unknown make or model",
                    List.of("compat"));
        }
    }
}
