package ai.motoria.coverage.service;

import ai.motoria.coverage.domain.Agreement;
import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.Partner;
import ai.motoria.coverage.domain.PartnerType;
import ai.motoria.coverage.dto.CoverageViews;
import ai.motoria.coverage.repository.AgreementRepository;
import ai.motoria.coverage.repository.PartnerRepository;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * add-respaldo-aliados D12 and D13: what the buyer sees before asking — the optional warranty plans with their starting
 * prices (24 months reserved), engine and transmission first, exclusions, terms still to be confirmed by the provider —
 * and the broker's configured name and license.
 */
class CoverageCatalogServiceTest {

    private final PartnerRepository partners = mock(PartnerRepository.class);
    private final AgreementRepository agreements = mock(AgreementRepository.class);
    private CoverageCatalogService service;
    private CoverageSettings settings;

    @BeforeEach
    void setUp() {
        settings = new CoverageSettings();
        settings.warrantyPlanPrices = "3:99,6:199,12:349,24:599";
        settings.warrantyEnabledMonths = "3,6,12";
        settings.warrantyCurrency = "USD";
        settings.warrantyExclusions = "PREEXISTING,WEAR_PARTS,MAINTENANCE";
        settings.warrantyDeductible = Optional.empty();
        settings.warrantyMaxClaim = Optional.empty();
        settings.warrantyWaitingDays = 30;
        settings.warrantyWaitingKm = 1000;
        settings.warrantyWorkshops = Optional.empty();
        settings.warrantyTermsVersion = "2026-12";
        settings.slaInReview = Duration.ofHours(4);
        settings.slaDiagnosis = Duration.ofHours(48);
        settings.slaQuoted = Duration.ofHours(24);
        settings.brokerEnabled = true;
        settings.brokerName = "GSI";
        settings.brokerLicense = Optional.of("SC-16-122");
        settings.brokerPartnerId = Optional.empty();
        service = new CoverageCatalogService();
        service.settings = settings;
        service.partners = partners;
        service.agreements = agreements;
        when(partners.activeOfType(any())).thenReturn(List.of());
    }

    @Test
    void thePlansStartAt99199And349And24MonthsIsReserved() {
        CoverageViews.WarrantyCatalog catalog = service.warranty();
        assertEquals(List.of(3, 6, 12, 24), catalog.plans().stream().map(CoverageViews.WarrantyPlan::months).toList());
        assertEquals(List.of(new BigDecimal("99"), new BigDecimal("199"), new BigDecimal("349"), new BigDecimal("599")),
                catalog.plans().stream().map(CoverageViews.WarrantyPlan::startingPrice).toList());
        assertEquals(List.of(true, true, true, false),
                catalog.plans().stream().map(CoverageViews.WarrantyPlan::available).toList());
        assertEquals(List.of(ClaimComponent.ENGINE, ClaimComponent.TRANSMISSION), catalog.components(),
                "engine and transmission first");
        assertEquals(List.of("PREEXISTING", "WEAR_PARTS", "MAINTENANCE"), catalog.exclusions());
        assertNull(catalog.deductible(), "por confirmar con el aliado");
        assertNull(catalog.maxClaimAmount());
        assertNull(catalog.workshops());
        assertEquals(30, catalog.waitingDays());
        assertEquals(4, catalog.reviewHours());
        assertEquals(48, catalog.diagnosisHours());
        assertEquals(24, catalog.decisionHours());
        assertFalse(catalog.partnerConfirmed(), "no provider agreement: in quote with the partner");
    }

    @Test
    void thePricesAreConfigurationAndTheDefaultsMatchThePlanMaestro() throws NoSuchFieldException {
        settings.warrantyPlanPrices = "3:109, 6:209 ,bad,12:x";
        settings.warrantyEnabledMonths = "3";
        CoverageViews.WarrantyCatalog catalog = service.warranty();
        assertEquals(2, catalog.plans().size(), "malformed pairs are skipped");
        assertTrue(catalog.plans().get(0).available());
        assertFalse(catalog.plans().get(1).available());
        assertEquals("3:99,6:199,12:349,24:599", CoverageSettings.class.getDeclaredField("warrantyPlanPrices")
                .getAnnotation(ConfigProperty.class).defaultValue());
        assertEquals("3,6,12", CoverageSettings.class.getDeclaredField("warrantyEnabledMonths")
                .getAnnotation(ConfigProperty.class).defaultValue());
    }

    @Test
    void aProviderAgreementInForceConfirmsTheTerms() {
        Partner provider = Partner.create("Garantías Demo", PartnerType.WARRANTY_PROVIDER);
        when(partners.activeOfType(PartnerType.WARRANTY_PROVIDER)).thenReturn(List.of(provider));
        Agreement agreement = Agreement.create(provider.getId(), CoverageProduct.WARRANTY, LocalDate.of(2026, 1, 1), "USD");
        agreement.sign(Instant.parse("2026-01-01T00:00:00Z"));
        when(agreements.inForce(eq(provider.getId()), eq(CoverageProduct.WARRANTY), any()))
                .thenReturn(Optional.of(agreement));
        assertTrue(service.warranty().partnerConfirmed());
    }

    @Test
    void theBrokerNameAndLicenseComeFromTheConfiguration() throws NoSuchFieldException {
        Partner broker = Partner.create("Corredora registrada", PartnerType.INSURANCE_BROKER);
        when(partners.activeOfType(PartnerType.INSURANCE_BROKER)).thenReturn(List.of(broker));
        CoverageViews.InsuranceBroker view = service.broker();
        assertTrue(view.available());
        assertEquals("GSI", view.name());
        assertEquals("SC-16-122", view.license());
        assertEquals("Corredora Demo (ficticia)", CoverageSettings.class.getDeclaredField("brokerName")
                .getAnnotation(ConfigProperty.class).defaultValue(), "the demo default is a fictitious broker");
    }

    @Test
    void aConfiguredPartnerIdMustBeAnActiveBroker() {
        Partner insurer = Partner.create("Aseguradora", PartnerType.INSURER);
        settings.brokerPartnerId = Optional.of(insurer.getId().toString());
        when(partners.findByIdOptional(insurer.getId())).thenReturn(Optional.of(insurer));
        assertTrue(service.brokerPartner().isEmpty(), "an insurer is not the broker");
        Partner broker = Partner.create("Corredora", PartnerType.INSURANCE_BROKER);
        settings.brokerPartnerId = Optional.of(broker.getId().toString());
        when(partners.findByIdOptional(broker.getId())).thenReturn(Optional.of(broker));
        assertEquals(broker, service.brokerPartner().orElseThrow());
        broker.setActive(false);
        assertTrue(service.brokerPartner().isEmpty());
    }
}
