package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogMake;
import ai.motoria.catalog.dto.CatalogRequests;
import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.exception.CatalogErrorCodes;
import ai.motoria.catalog.mapper.CatalogViewMapper;
import ai.motoria.catalog.repository.CatalogMakeRepository;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.MediaPort;
import io.quarkus.cache.CacheInvalidateAll;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.security.SecureRandom;

/**
 * Logos of the makes (add-logos-marcas). Only an ADMIN uploads, replaces, removes, shows or withdraws a logo; the
 * portal identifies the vehicles with it and never suggests an alliance or an endorsement. The file is checked and
 * sanitized ({@link MakeLogoFiles}) and stored as it is, with a new key each time so that no browser keeps an old one.
 * Every change empties the cache of the makes and is written in the audit trail.
 */
@ApplicationScoped
public class CatalogMakeLogoService {

    private static final SecureRandom RANDOM = new SecureRandom();

    @Inject
    CatalogMakeRepository makeRepository;

    @Inject
    CatalogAuditTrail auditTrail;

    @Inject
    MediaPort mediaPort;

    Clock clock = Clock.systemUTC();

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.MAKES_CACHE)
    public CatalogViews.MakeView upload(String code, CatalogRequests.UploadLogo request) {
        CatalogMake make = find(code);
        byte[] raw;
        try {
            raw = Base64.getMimeDecoder().decode(stripDataPrefix(request.contentBase64()));
        } catch (IllegalArgumentException exception) {
            throw invalid("The file is not valid base64");
        }
        MakeLogoFiles.Checked checked;
        try {
            checked = MakeLogoFiles.check(raw);
        } catch (SvgLogoSanitizer.Rejected rejected) {
            throw invalid(rejected.getMessage());
        }
        auditTrail.record(make.hasLogo() ? "REPLACE_MAKE_LOGO" : "UPLOAD_MAKE_LOGO", make.getCode());
        String previous = make.getLogoKey();
        String key = "catalog/logos/" + make.getCode().toLowerCase(Locale.ROOT) + "-"
                + HexFormat.of().formatHex(randomBytes()) + "." + checked.extension();
        mediaPort.publishPublicFile(key, checked.content(), checked.contentType());
        make.replaceLogo(key, checked.contentType(), Instant.now(clock));
        deleteQuietly(previous);
        return CatalogViewMapper.make(make, this::publicUrl, true);
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.MAKES_CACHE)
    public CatalogViews.MakeView remove(String code) {
        CatalogMake make = find(code);
        auditTrail.record("REMOVE_MAKE_LOGO", make.getCode());
        String previous = make.getLogoKey();
        make.removeLogo(Instant.now(clock));
        deleteQuietly(previous);
        return CatalogViewMapper.make(make, this::publicUrl, true);
    }

    @Transactional
    @CacheInvalidateAll(cacheName = CatalogQueryService.MAKES_CACHE)
    public CatalogViews.MakeView setEnabled(String code, CatalogRequests.SetLogoEnabled request) {
        CatalogMake make = find(code);
        boolean enabled = Boolean.TRUE.equals(request.enabled());
        if (enabled && !make.hasLogo()) {
            throw new InvalidStateException(CatalogErrorCodes.CATALOG_LOGO_MISSING, "The make has no logo");
        }
        auditTrail.record(enabled ? "SHOW_MAKE_LOGO" : "HIDE_MAKE_LOGO", make.getCode());
        make.setLogoEnabled(enabled, Instant.now(clock));
        return CatalogViewMapper.make(make, this::publicUrl, true);
    }

    /**
     * Public URL of a logo, or null when the storage has no public address configured (the make is still listed,
     * without its logo).
     */
    public String publicUrl(String key) {
        try {
            return mediaPort.publicFileUrl(key);
        } catch (RuntimeException exception) {
            Log.debugv("catalog.logo url unavailable key={0}", key);
            return null;
        }
    }

    private void deleteQuietly(String key) {
        if (key == null) {
            return;
        }
        try {
            mediaPort.deletePublicFile(key);
        } catch (RuntimeException exception) {
            // The row no longer points to it: an orphan file in the public bucket is harmless.
            Log.warnv("catalog.logo old file not deleted key={0} reason={1}", key, exception.getClass().getSimpleName());
        }
    }

    private CatalogMake find(String code) {
        return makeRepository.findByIdOptional(code == null ? "" : code.trim())
                .orElseThrow(() -> new NotFoundException(CatalogErrorCodes.CATALOG_MAKE_NOT_FOUND, "Unknown make: " + code));
    }

    static String stripDataPrefix(String value) {
        if (value == null) {
            return "";
        }
        int comma = value.indexOf(',');
        return value.startsWith("data:") && comma > 0 ? value.substring(comma + 1) : value;
    }

    private static byte[] randomBytes() {
        byte[] bytes = new byte[6];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static InvalidRequestException invalid(String message) {
        return new InvalidRequestException(CatalogErrorCodes.CATALOG_LOGO_INVALID, message);
    }
}
