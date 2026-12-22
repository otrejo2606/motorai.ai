package ai.motoria.parts.service;

import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.Roles;
import ai.motoria.parts.domain.DriveRequirement;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsKit;
import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.PartsTestData;
import ai.motoria.parts.domain.StoreKind;
import ai.motoria.parts.domain.WheelSpec;
import ai.motoria.parts.dto.FitRequests;
import ai.motoria.parts.dto.FitViews;
import ai.motoria.parts.repository.PartBrandRepository;
import ai.motoria.parts.repository.PartOfferRepository;
import ai.motoria.parts.repository.PartsKitRepository;
import ai.motoria.parts.repository.PartsStoreRepository;
import ai.motoria.parts.repository.WheelSpecRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-accesorios-compatibles: wheel data and kits in the backoffice; the kit discount is ADMIN only. */
class FitAdminServiceTest {

    private final FitAdminService service = new FitAdminService();
    private PartOffer snorkel;
    private PartOffer tires;

    @BeforeEach
    void setUp() {
        service.wheelSpecs = mock(WheelSpecRepository.class);
        service.kits = mock(PartsKitRepository.class);
        service.offers = mock(PartOfferRepository.class);
        service.stores = mock(PartsStoreRepository.class);
        service.brands = mock(PartBrandRepository.class);
        service.categoryService = mock(CategoryService.class);
        service.currentUser = mock(CurrentUser.class);
        PartsStore store = PartsStore.apply(UUID.randomUUID(), new PartsStore.Profile("Tienda", "Tienda SA",
                "3101000003", StoreKind.ACCESSORIES, "ALAJUELA", "Alajuela", "Calle 3", "2222-0003", "t@example.cr",
                null));
        store.approve(null, "bo", Instant.now());
        snorkel = PartsTestData.item(store.getId(), "off-road", 189_000, true, List.of());
        tires = PartsTestData.offer(store.getId(), UUID.randomUUID(), 118_500, true);
        when(service.offers.findById(snorkel.getId())).thenReturn(snorkel);
        when(service.offers.findById(tires.getId())).thenReturn(tires);
        when(service.stores.byIds(anyList())).thenReturn(List.of(store));
        when(service.brands.all()).thenReturn(List.of());
        when(service.categoryService.names(anyCollection())).thenReturn(Map.of());
    }

    private FitRequests.SaveKit kit(String discount) {
        return new FitRequests.SaveKit("Kit Aventura 4x4", "Tres tiendas", new BigDecimal(discount), true,
                DriveRequirement.FOUR_BY_FOUR, List.of("SUV"), null, null, null, null,
                List.of(new FitRequests.KitItem(snorkel.getId(), 1), new FitRequests.KitItem(tires.getId(), 4)), 10);
    }

    @Test
    void theBackofficeAssemblesAKitWithoutDiscount() {
        when(service.currentUser.hasRole(Roles.ADMIN)).thenReturn(false);
        FitViews.KitAdmin view = service.createKit(kit("0"));
        assertEquals(new BigDecimal("663000"), view.listTotal());
        assertTrue(view.available());
        assertThrows(ForbiddenOperationException.class, () -> service.createKit(kit("10")));
    }

    @Test
    void onlyAdminChangesTheDiscount() {
        when(service.currentUser.hasRole(Roles.ADMIN)).thenReturn(true);
        FitViews.KitAdmin created = service.createKit(kit("10"));
        assertEquals(new BigDecimal("66300"), created.discount());
        ArgumentCaptor<PartsKit> saved = ArgumentCaptor.forClass(PartsKit.class);
        verify(service.kits).persist(saved.capture());
        when(service.kits.findById(saved.getValue().getId())).thenReturn(saved.getValue());

        when(service.currentUser.hasRole(Roles.ADMIN)).thenReturn(false);
        FitViews.KitAdmin renamed = service.updateKit(saved.getValue().getId(), kit("10"));
        assertEquals(new BigDecimal("10.00"), renamed.discountPct(), "same discount: the backoffice may edit");
        assertThrows(ForbiddenOperationException.class, () -> service.updateKit(saved.getValue().getId(), kit("15")));
    }

    @Test
    void aKitNeedsExistingOffersAndShowsWhatIsUnavailable() {
        when(service.currentUser.hasRole(Roles.ADMIN)).thenReturn(true);
        FitRequests.SaveKit unknown = new FitRequests.SaveKit("Kit", null, BigDecimal.ZERO, true, null, List.of(),
                null, null, null, null, List.of(new FitRequests.KitItem(UUID.randomUUID(), 1)), 10);
        assertThrows(NotFoundException.class, () -> service.createKit(unknown));
        snorkel.pause();
        assertFalse(service.createKit(kit("5")).available());
        FitRequests.SaveKit repeated = new FitRequests.SaveKit("Kit", null, BigDecimal.ZERO, true, null, List.of(),
                null, null, null, null, List.of(new FitRequests.KitItem(tires.getId(), 1),
                new FitRequests.KitItem(tires.getId(), 2)), 10);
        assertThrows(InvalidRequestException.class, () -> service.createKit(repeated));
    }

    @Test
    void wheelDataIsCheckedAgainstTheCatalog() {
        FitRequests.SaveWheelSpec spec = new FitRequests.SaveWheelSpec("MITSUBISHI", "MITSUBISHI.MONTERO-SPORT",
                2009, 2015, "6×139,7", new BigDecimal("67.1"), 10, 46, "FOUR_WD", "SUV", "265/65 R17");
        FitViews.WheelSpec view = service.createWheelSpec(spec);
        assertEquals("6x139.7", view.boltPattern());
        assertEquals("265/65R17", view.tireSize());
        verify(service.wheelSpecs).persist(any(WheelSpec.class));

        assertThrows(InvalidRequestException.class, () -> service.createWheelSpec(new FitRequests.SaveWheelSpec(
                "MITSUBISHI", "MITSUBISHI.MONTERO-SPORT", 2009, 2015, "6-139", null, null, null, null, null, null)));
        assertThrows(InvalidRequestException.class, () -> service.createWheelSpec(new FitRequests.SaveWheelSpec(
                "MITSUBISHI", "TOYOTA.HILUX", 2009, 2015, "6x139.7", null, null, null, null, null, null)));
        doThrow(new InvalidRequestException("PARTS_COMPAT_INVALID", "Unknown")).when(service.categoryService)
                .requireKnown(anyList());
        assertThrows(InvalidRequestException.class, () -> service.createWheelSpec(spec));
        verify(service.wheelSpecs, org.mockito.Mockito.times(1)).persist(any(WheelSpec.class));
        verify(service.kits, never()).persist(any(PartsKit.class));
    }
}
