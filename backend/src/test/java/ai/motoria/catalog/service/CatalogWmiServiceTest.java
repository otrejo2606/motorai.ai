package ai.motoria.catalog.service;

import ai.motoria.catalog.domain.CatalogEnums;
import ai.motoria.catalog.domain.CatalogMake;
import ai.motoria.catalog.domain.CatalogWmi;
import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.repository.CatalogMakeRepository;
import ai.motoria.catalog.repository.CatalogWmiRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * add-catalogo-vehiculos (design D6): the VIN suggests and checks the make through its WMI and never blocks. Written,
 * not run.
 */
@ExtendWith(MockitoExtension.class)
class CatalogWmiServiceTest {

    @Mock
    CatalogWmiRepository wmiRepository;

    @Mock
    CatalogMakeRepository makeRepository;

    @InjectMocks
    CatalogWmiService service;

    private static CatalogWmi toyotaWmi() {
        CatalogWmi wmi = mock(CatalogWmi.class);
        when(wmi.getWmi()).thenReturn("JTD");
        when(wmi.getManufacturerCode()).thenReturn("TOYOTA-MOTOR");
        when(wmi.getManufacturerName()).thenReturn("TOYOTA MOTOR CORPORATION");
        when(wmi.getCountryName()).thenReturn("JAPAN");
        when(wmi.getVehicleType()).thenReturn(CatalogEnums.VehicleType.AUTOMOVIL);
        return wmi;
    }

    @Test
    void aKnownWmiSuggestsTheMakesOfItsManufacturerAndChecksTheChosenOne() {
        CatalogWmi wmi = toyotaWmi();
        when(wmiRepository.findActive("JTD")).thenReturn(Optional.of(wmi));
        when(makeRepository.listByManufacturer("TOYOTA-MOTOR")).thenReturn(List.of(
                CatalogMake.create("TOYOTA", "Toyota", "AUTOMOVIL"), CatalogMake.create("LEXUS", "Lexus", "AUTOMOVIL")));

        CatalogViews.VinSuggestionView view = service.suggest("jtdbr32e720123456", "TOYOTA");

        assertEquals("JTDBR32E720123456", view.vin());
        assertTrue(view.valid());
        assertEquals("ASIA", view.region());
        assertEquals("JTD", view.wmi());
        assertEquals("TOYOTA-MOTOR", view.manufacturerCode());
        assertEquals("AUTOMOVIL", view.vehicleType());
        assertEquals(2, view.makes().size());
        assertEquals(Boolean.TRUE, view.makeConsistent());
    }

    @Test
    void aMakeOfAnotherManufacturerIsReportedButNotBlocked() {
        CatalogWmi wmi = toyotaWmi();
        when(wmiRepository.findActive("JTD")).thenReturn(Optional.of(wmi));
        when(makeRepository.listByManufacturer("TOYOTA-MOTOR"))
                .thenReturn(List.of(CatalogMake.create("TOYOTA", "Toyota", "AUTOMOVIL")));

        CatalogViews.VinSuggestionView view = service.suggest("JTDBR32E720123456", "NISSAN");

        assertEquals(Boolean.FALSE, view.makeConsistent());
    }

    @Test
    void anUnknownOrInvalidVinGivesAnEmptySuggestion() {
        CatalogViews.VinSuggestionView view = service.suggest("XYZ", "TOYOTA");

        assertFalse(view.valid());
        assertNull(view.wmi());
        assertTrue(view.makes().isEmpty());
        assertNull(view.makeConsistent(), "nothing to compare with");
    }

    @Test
    void singleMakeOnlyWhenTheManufacturerHasOneMake() {
        CatalogWmi wmi = mock(CatalogWmi.class);
        when(wmi.getManufacturerCode()).thenReturn("TOYOTA-MOTOR");
        when(wmiRepository.findActive("JTD")).thenReturn(Optional.of(wmi));
        when(makeRepository.listByManufacturer("TOYOTA-MOTOR")).thenReturn(List.of(
                CatalogMake.create("TOYOTA", "Toyota", "AUTOMOVIL"), CatalogMake.create("LEXUS", "Lexus", "AUTOMOVIL")));

        assertEquals(Optional.empty(), service.singleMake("JTDBR32E720123456"));
        assertEquals(Optional.empty(), service.singleMake(null));
    }
}
