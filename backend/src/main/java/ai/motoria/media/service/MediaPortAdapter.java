package ai.motoria.media.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.PhotoAngleCheckResult;
import ai.motoria.common.port.PhotoSlotSnapshot;
import ai.motoria.common.port.SimilarPhoto;
import ai.motoria.media.domain.PhotoProtocolCategories;
import ai.motoria.media.domain.MediaKind;
import ai.motoria.media.domain.MediaObject;
import ai.motoria.media.exception.MediaErrorCodes;
import ai.motoria.media.integration.ObjectStoragePort;
import ai.motoria.media.integration.PdfPageRenderer;
import ai.motoria.media.integration.PresignedUrl;
import ai.motoria.media.integration.RenderedPage;
import ai.motoria.media.mapper.MediaMapper;
import ai.motoria.media.repository.MediaObjectRepository;
import ai.motoria.media.repository.PhotoProtocolSlotRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of the shared {@link MediaPort} owned by the media module.
 */
@ApplicationScoped
public class MediaPortAdapter implements MediaPort {

    @Inject
    MediaObjectRepository mediaObjectRepository;

    @Inject
    PhotoProtocolSlotRepository photoProtocolSlotRepository;

    @Inject
    ObjectStoragePort objectStorage;

    @Inject
    PdfPageRenderer pdfPageRenderer;

    @Inject
    MediaAccessService mediaAccessService;

    @Inject
    MediaPolicy mediaPolicy;

    @Inject
    MediaMapper mediaMapper;

    @Inject
    PhotoAngleCheckService photoAngleCheckService;

    @Inject
    PerceptualHashService perceptualHashService;

    @ConfigProperty(name = "motoria.media.read-url-ttl", defaultValue = "PT5M")
    Duration generatedReadUrlTtl;

    @ConfigProperty(name = "motoria.media.pdf.max-pages", defaultValue = "10")
    int maxPdfPages;

    @ConfigProperty(name = "motoria.media.pdf.render-dpi", defaultValue = "110")
    float renderDpi;

    @Override
    public Optional<MediaSnapshot> findMedia(UUID mediaId) {
        return mediaObjectRepository.findByIdOptional(mediaId)
                .map(media -> mediaMapper.toSnapshot(media,
                        media.getPublicKey() == null ? null : objectStorage.publicUrl(media.getPublicKey())));
    }

    @Override
    public List<PhotoSlotSnapshot> photoProtocol(String countryCode, String category) {
        String kind = PhotoProtocolCategories.normalize(category);
        return photoProtocolSlotRepository.listByCountry(countryCode, kind == null ? PhotoProtocolCategories.CAR : kind)
                .stream()
                .map(mediaMapper::toSnapshot)
                .toList();
    }

    @Override
    @Transactional
    public byte[] readContent(UUID mediaId, String purpose) {
        MediaObject media = findConfirmed(mediaId);
        byte[] content = objectStorage.read(media.getStorageKey(), mediaPolicy.maxSize(media.getKind()));
        mediaAccessService.logAccess(media.getId(), purpose);
        return content;
    }

    @Override
    @Transactional
    public byte[] readPublicCopy(UUID mediaId, String purpose) {
        MediaObject media = findConfirmed(mediaId);
        if (media.getPublicKey() == null) {
            throw new NotFoundException(MediaErrorCodes.MEDIA_NOT_FOUND, "The media has no public copy");
        }
        byte[] content = objectStorage.readPublic(media.getPublicKey(), mediaPolicy.maxSize(media.getKind()));
        mediaAccessService.logAccess(media.getId(), purpose);
        return content;
    }

    @Override
    public String publishPublicImage(String key, byte[] jpeg) {
        if (key == null || !key.matches("[a-z0-9][a-z0-9/_.-]{0,200}") || key.contains("..")) {
            throw new IllegalArgumentException("Invalid public key");
        }
        objectStorage.putPublic(key, jpeg, MediaPolicy.JPEG);
        return objectStorage.publicUrl(key);
    }

    @Override
    public String publishPublicFile(String key, byte[] content, String contentType) {
        checkPublicKey(key);
        objectStorage.putPublic(key, Objects.requireNonNull(content), Objects.requireNonNull(contentType));
        return objectStorage.publicUrl(key);
    }

    @Override
    public String publicFileUrl(String key) {
        checkPublicKey(key);
        return objectStorage.publicUrl(key);
    }

    @Override
    public void deletePublicFile(String key) {
        checkPublicKey(key);
        objectStorage.deletePublic(key);
    }

    private static void checkPublicKey(String key) {
        if (key == null || !key.matches("[a-z0-9][a-z0-9/_.-]{0,200}") || key.contains("..")) {
            throw new IllegalArgumentException("Invalid public key");
        }
    }

    @Override
    public void storeGeneratedFile(String key, byte[] content, String contentType) {
        objectStorage.putPrivate(generatedKey(key), Objects.requireNonNull(content), Objects.requireNonNull(contentType));
    }

    @Override
    public byte[] readGeneratedFile(String key, long maxBytes) {
        return objectStorage.read(generatedKey(key), maxBytes);
    }

    @Override
    public MediaReadUrl generatedFileReadUrl(String key) {
        PresignedUrl presigned = objectStorage.presignRead(generatedKey(key), generatedReadUrlTtl);
        return new MediaReadUrl(null, presigned.url(), presigned.expiresAt());
    }

    @Override
    public void deleteGeneratedFile(String key) {
        objectStorage.delete(generatedKey(key));
    }

    private static String generatedKey(String key) {
        if (key == null || !key.startsWith("generated/") || !key.matches("[a-z0-9][a-z0-9/_.-]{0,200}")
                || key.contains("..")) {
            throw new IllegalArgumentException("Invalid generated file key");
        }
        return key;
    }

    /**
     * Own transaction: a failure while rendering never marks the caller's transaction (for example the analyst's
     * review detail) for rollback, and the access log of the successful part is kept.
     */
    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public List<UUID> ensurePdfPageImages(UUID pdfMediaId) {
        List<MediaObject> existing = mediaObjectRepository.listPageImages(pdfMediaId);
        if (!existing.isEmpty()) {
            return existing.stream().map(MediaObject::getId).toList();
        }
        MediaObject source = findConfirmed(pdfMediaId);
        // Registry PDFs and notary application PDFs (add-inscripcion-notarios) are shown to the analyst as page images.
        boolean renderable = source.getKind() == MediaKind.REGISTRY_DOCUMENT || source.getKind() == MediaKind.NOTARY_DOCUMENT;
        if (!renderable || !MediaPolicy.PDF.equals(source.getContentType())) {
            throw new BusinessRuleException(MediaErrorCodes.MEDIA_NOT_A_PDF, "The file is not a renderable PDF");
        }
        byte[] pdf = objectStorage.read(source.getStorageKey(), mediaPolicy.maxSize(source.getKind()));
        mediaAccessService.logAccess(source.getId(), "RENDER_PAGES");
        List<UUID> pageIds = new ArrayList<>();
        Instant now = Instant.now();
        String pagePrefix = source.getKind() == MediaKind.NOTARY_DOCUMENT ? "notary-pages/" : "registry-pages/";
        for (RenderedPage page : pdfPageRenderer.render(pdf, maxPdfPages, renderDpi)) {
            String key = pagePrefix + source.getId() + "/" + page.pageNumber() + ".png";
            objectStorage.putPrivate(key, page.png(), MediaPolicy.PNG);
            MediaObject pageImage = MediaObject.pageImage(source, page.pageNumber(), key, page.png().length,
                    MediaUploadService.sha256(page.png()), page.width(), page.height(), now);
            mediaObjectRepository.persist(pageImage);
            pageIds.add(pageImage.getId());
        }
        try {
            mediaObjectRepository.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(MediaErrorCodes.MEDIA_PAGES_IN_PROGRESS,
                        "The document pages are being prepared; try again");
            }
            throw exception;
        }
        return pageIds;
    }

    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public MediaReadUrl createReadUrl(UUID mediaId, String purpose) {
        MediaObject media = findConfirmed(mediaId);
        PresignedUrl presigned = mediaAccessService.presignAndLog(media, purpose);
        return new MediaReadUrl(media.getId(), presigned.url(), presigned.expiresAt());
    }

    /**
     * Not transactional: the classifier call must run without a database transaction (add-captura-guiada-fotos).
     */
    @Override
    public PhotoAngleCheckResult checkPhotoAngle(UUID mediaId, String expectedSlot) {
        return photoAngleCheckService.check(mediaId, expectedSlot);
    }

    @Override
    public Optional<Long> perceptualHash(UUID mediaId) {
        return perceptualHashService.ensureHash(mediaId);
    }

    @Override
    public List<SimilarPhoto> findSimilarPhotos(UUID mediaId, int maxDistance, int limit) {
        Optional<Long> hash = perceptualHashService.ensureHash(mediaId);
        if (hash.isEmpty()) {
            return List.of();
        }
        return perceptualHashService.findSimilar(mediaId, hash.get(), maxDistance, limit);
    }

    private MediaObject findConfirmed(UUID mediaId) {
        return mediaObjectRepository.findByIdOptional(mediaId)
                .filter(MediaObject::isConfirmed)
                .orElseThrow(() -> new NotFoundException(MediaErrorCodes.MEDIA_NOT_FOUND, "Media not found"));
    }
}
