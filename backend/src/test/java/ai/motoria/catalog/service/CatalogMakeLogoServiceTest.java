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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-logos-marcas: upload, validation, the switch and the public view without withdrawn logos. */
class CatalogMakeLogoServiceTest {

    private static final String SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><path d=\"M0 0h10v10z\" fill=\"#EB0A1E\"/></svg>";

    private final CatalogMakeRepository makeRepository = mock(CatalogMakeRepository.class);
    private final MediaPort mediaPort = mock(MediaPort.class);
    private final CatalogAuditTrail auditTrail = mock(CatalogAuditTrail.class);
    private final CatalogMakeLogoService service = new CatalogMakeLogoService();
    private CatalogMake make;

    @BeforeEach
    void setUp() {
        service.makeRepository = makeRepository;
        service.mediaPort = mediaPort;
        service.auditTrail = auditTrail;
        make = CatalogMake.create("MARCA-A", "Marca A", "AUTOMOVIL");
        when(makeRepository.findByIdOptional("MARCA-A")).thenReturn(Optional.of(make));
        when(makeRepository.findByIdOptional("NADA")).thenReturn(Optional.empty());
        when(mediaPort.publicFileUrl(anyString())).thenAnswer(call -> "https://media.test/" + call.getArgument(0));
        when(mediaPort.publishPublicFile(anyString(), any(), anyString()))
                .thenAnswer(call -> "https://media.test/" + call.getArgument(0));
    }

    private static CatalogRequests.UploadLogo upload(String content) {
        return new CatalogRequests.UploadLogo("logo.svg",
                Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void uploadStoresTheSanitizedFileUnderANewKeyAndShowsIt() {
        CatalogViews.MakeView view = service.upload("MARCA-A", upload(SVG));

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(mediaPort).publishPublicFile(key.capture(), any(), eq("image/svg+xml"));
        assertTrue(key.getValue().matches("catalog/logos/marca-a-[0-9a-f]{12}\\.svg"), key.getValue());
        assertEquals("https://media.test/" + key.getValue(), view.logoUrl());
        assertEquals("SVG", view.logoType());
        assertEquals(Boolean.TRUE, view.logoEnabled());
        assertTrue(make.isLogoEnabled());
        verify(auditTrail).record("UPLOAD_MAKE_LOGO", "MARCA-A");
    }

    @Test
    void dataUrlPrefixIsAccepted() {
        String body = "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(SVG.getBytes(StandardCharsets.UTF_8));
        service.upload("MARCA-A", new CatalogRequests.UploadLogo(null, body));
        assertTrue(make.hasLogo());
    }

    @Test
    void replacingDeletesTheOldFile() {
        service.upload("MARCA-A", upload(SVG));
        String first = make.getLogoKey();
        service.upload("MARCA-A", upload(SVG));

        verify(mediaPort).deletePublicFile(first);
        assertFalse(first.equals(make.getLogoKey()));
        verify(auditTrail).record("REPLACE_MAKE_LOGO", "MARCA-A");
    }

    @Test
    void maliciousSvgIsRejectedAndNothingIsStored() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class, () -> service.upload("MARCA-A",
                upload("<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(document.cookie)</script></svg>")));

        assertEquals(CatalogErrorCodes.CATALOG_LOGO_INVALID, error.getCode());
        verify(mediaPort, never()).publishPublicFile(anyString(), any(), anyString());
        assertFalse(make.hasLogo());
    }

    @Test
    void notBase64IsRejected() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class,
                () -> service.upload("MARCA-A", new CatalogRequests.UploadLogo(null, "%%%not base64%%%")));
        assertEquals(CatalogErrorCodes.CATALOG_LOGO_INVALID, error.getCode());
    }

    @Test
    void unknownMakeIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.upload("NADA", upload(SVG)));
    }

    @Test
    void switchWithdrawsTheLogoFromThePublicViewButNotFromTheAdminOne() {
        service.upload("MARCA-A", upload(SVG));
        CatalogViews.MakeView admin = service.setEnabled("MARCA-A", new CatalogRequests.SetLogoEnabled(false));

        assertEquals(Boolean.FALSE, admin.logoEnabled());
        assertTrue(admin.logoUrl() != null);
        CatalogViews.MakeView publicView = CatalogViewMapper.make(make, service::publicUrl, false);
        assertNull(publicView.logoUrl());
        assertNull(publicView.logoType());
        assertNull(publicView.logoEnabled());
        verify(auditTrail).record("HIDE_MAKE_LOGO", "MARCA-A");

        service.setEnabled("MARCA-A", new CatalogRequests.SetLogoEnabled(true));
        assertTrue(CatalogViewMapper.make(make, service::publicUrl, false).logoUrl().startsWith("https://media.test/"));
    }

    @Test
    void aMakeWithoutLogoCannotShowOne() {
        InvalidStateException error = assertThrows(InvalidStateException.class,
                () -> service.setEnabled("MARCA-A", new CatalogRequests.SetLogoEnabled(true)));
        assertEquals(CatalogErrorCodes.CATALOG_LOGO_MISSING, error.getCode());
    }

    @Test
    void removeDeletesTheFileAndLeavesOnlyTheName() {
        service.upload("MARCA-A", upload(SVG));
        String key = make.getLogoKey();
        CatalogViews.MakeView view = service.remove("MARCA-A");

        verify(mediaPort).deletePublicFile(key);
        assertNull(view.logoUrl());
        assertEquals(Boolean.FALSE, view.logoEnabled());
        assertFalse(make.hasLogo());
    }

    @Test
    void publicCatalogListsOnlyEnabledLogos() {
        CatalogMake shown = CatalogMake.create("MARCA-B", "Marca B", "AUTOMOVIL");
        shown.replaceLogo("catalog/logos/marca-b-1.svg", "image/svg+xml", Instant.now());
        CatalogMake hidden = CatalogMake.create("MARCA-C", "Marca C", "AUTOMOVIL");
        hidden.replaceLogo("catalog/logos/marca-c-1.png", "image/png", Instant.now());
        hidden.setLogoEnabled(false, Instant.now());
        CatalogMake none = CatalogMake.create("MARCA-D", "Marca D", "AUTOMOVIL");
        when(makeRepository.listMakes(true)).thenReturn(List.of(shown, hidden, none));
        CatalogQueryService query = new CatalogQueryService();
        query.makeRepository = makeRepository;
        query.logoService = service;

        List<CatalogViews.MakeView> makes = query.activeMakes();

        assertEquals("https://media.test/catalog/logos/marca-b-1.svg", makes.get(0).logoUrl());
        assertNull(makes.get(1).logoUrl());
        assertNull(makes.get(2).logoUrl());
        makes.forEach(view -> assertNull(view.logoEnabled()));
    }

    @Test
    void storageWithoutPublicAddressListsTheMakeWithoutLogo() {
        when(mediaPort.publicFileUrl(anyString())).thenThrow(new IllegalStateException("not configured"));
        make.replaceLogo("catalog/logos/marca-a-1.svg", "image/svg+xml", Instant.now());
        assertNull(CatalogViewMapper.make(make, service::publicUrl, false).logoUrl());
    }
}
