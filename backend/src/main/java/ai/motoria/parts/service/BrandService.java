package ai.motoria.parts.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.MediaPort;
import ai.motoria.parts.domain.PartBrand;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.repository.PartBrandRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Product brands and their logos (add-marketplace-accesorios). The backoffice creates brands and uploads a logo: PNG and
 * JPEG are re-encoded as PNG and SVG is sanitized ({@link LogoSanitizer}) before going to the public bucket under
 * {@code parts/brands/<id>/<hash>.<ext>}. The logo can be withdrawn with a switch; the portal then shows the name.
 */
@ApplicationScoped
public class BrandService {

    @Inject
    PartBrandRepository brands;

    @Inject
    MediaPort mediaPort;

    @Inject
    PartsSettings settings;

    @Transactional
    public List<PartsViews.Brand> active() {
        return brands.all().stream().filter(PartBrand::isActive).map(PartsViewMapper::brand).toList();
    }

    @Transactional
    public List<PartsViews.Brand> all() {
        return brands.all().stream().map(PartsViewMapper::brand).toList();
    }

    @Transactional
    @Audited
    public PartsViews.Brand create(PartsRequests.SaveBrand request) {
        String slug = PartBrand.slugOf(request.name());
        if (brands.bySlug(slug).isPresent()) {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_BRAND_DUPLICATE, "The brand already exists");
        }
        PartBrand brand = PartBrand.create(request.name(), request.sortOrder());
        brand.update(request.active(), request.sortOrder());
        brands.persist(brand);
        return PartsViewMapper.brand(brand);
    }

    @Transactional
    @Audited
    public PartsViews.Brand update(UUID id, PartsRequests.SaveBrand request) {
        PartBrand brand = brand(id);
        String slug = PartBrand.slugOf(request.name());
        brands.bySlug(slug).filter(other -> !other.getId().equals(id)).ifPresent(other -> {
            throw new BusinessRuleException(PartsErrorCodes.PARTS_BRAND_DUPLICATE, "The brand already exists");
        });
        brand.rename(request.name());
        brand.update(request.active(), request.sortOrder());
        return PartsViewMapper.brand(brand);
    }

    @Transactional
    @Audited
    public PartsViews.Brand uploadLogo(UUID id, PartsRequests.Logo request) {
        PartBrand brand = brand(id);
        LogoSanitizer.Logo logo;
        try {
            logo = LogoSanitizer.sanitizeBase64(request.contentBase64(), settings.logoMaxBytes());
        } catch (LogoSanitizer.InvalidLogoException exception) {
            throw new InvalidRequestException(exception.tooLarge() ? PartsErrorCodes.PARTS_LOGO_TOO_LARGE
                    : PartsErrorCodes.PARTS_LOGO_INVALID, exception.getMessage());
        }
        String key = "parts/brands/" + brand.getId() + "/" + hash(logo.content()) + "." + logo.extension();
        String url = mediaPort.publishPublicFile(key, logo.content(), logo.contentType());
        brand.attachLogo(url, logo.contentType());
        Log.infov("parts.brand.logo brand={0} type={1} bytes={2}", id, logo.contentType(), logo.content().length);
        return PartsViewMapper.brand(brand);
    }

    @Transactional
    @Audited
    public PartsViews.Brand switchLogo(UUID id, boolean enabled) {
        PartBrand brand = brand(id);
        try {
            brand.enableLogo(enabled);
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(PartsErrorCodes.PARTS_LOGO_INVALID, exception.getMessage());
        }
        return PartsViewMapper.brand(brand);
    }

    PartBrand brand(UUID id) {
        PartBrand brand = id == null ? null : brands.findById(id);
        if (brand == null) {
            throw new NotFoundException(PartsErrorCodes.PARTS_BRAND_NOT_FOUND, "Brand not found");
        }
        return brand;
    }

    static String hash(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)).substring(0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
