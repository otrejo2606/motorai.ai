package ai.motoria.common.domain;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The value lists of the portals ({@code frontend/packages/api/src/types.ts}) and the enums of the backend must hold
 * the same codes (add-busqueda-dinamica 4.7): a value missing in the portal is never offered, and a value only in the
 * portal is rejected by the backend with 400.
 */
class FrontendEnumSyncTest {

    private static final Path TYPES = Path.of("../frontend/packages/api/src/types.ts");

    private static final Map<String, Class<? extends Enum<?>>> PAIRS = new LinkedHashMap<>();

    static {
        PAIRS.put("LISTING_STATUSES", ai.motoria.common.domain.ListingStatus.class);
        PAIRS.put("LISTING_CATEGORIES", ai.motoria.listing.domain.ListingCategory.class);
        PAIRS.put("SELLER_KINDS", ai.motoria.listing.domain.SellerKind.class);
        PAIRS.put("VEHICLE_STOCKS", ai.motoria.listing.domain.VehicleStock.class);
        PAIRS.put("TRUST_LEVELS", ai.motoria.listing.domain.TrustLevel.class);
        PAIRS.put("VEHICLE_CONDITIONS", ai.motoria.listing.domain.VehicleCondition.class);
        PAIRS.put("PROVINCES", ai.motoria.listing.domain.Province.class);
        PAIRS.put("FUELS", ai.motoria.listing.domain.Fuel.class);
        PAIRS.put("TRANSMISSIONS", ai.motoria.listing.domain.Transmission.class);
        PAIRS.put("PHOTO_ANGLE_STATUSES", ai.motoria.listing.domain.PhotoAngleStatus.class);
        PAIRS.put("PHOTO_REVIEW_DECISIONS", ai.motoria.listing.domain.PhotoReviewDecision.class);
        PAIRS.put("PHOTO_REJECTION_REASONS", ai.motoria.listing.domain.PhotoRejectionReason.class);
        PAIRS.put("PHOTO_ANOMALIES", ai.motoria.listing.domain.PhotoAnomaly.class);
        PAIRS.put("VEHICLE_STATUSES", ai.motoria.vehicle.domain.VehicleStatus.class);
        PAIRS.put("ENCUMBRANCE_TYPES", ai.motoria.vehicle.domain.EncumbranceType.class);
        PAIRS.put("ATTRIBUTE_SOURCES", ai.motoria.vehicle.domain.AttributeSource.class);
        PAIRS.put("MEDIA_KINDS", ai.motoria.media.domain.MediaKind.class);
        PAIRS.put("MEDIA_STATUSES", ai.motoria.media.domain.MediaStatus.class);
        PAIRS.put("CONSENT_TYPES", ai.motoria.user.domain.ConsentType.class);
        PAIRS.put("IDENTITY_VERIFICATION_STATUSES", ai.motoria.user.domain.IdentityVerificationStatus.class);
        PAIRS.put("CERTIFICATION_LEVELS", ai.motoria.listing.domain.CertificationLevel.class);
        PAIRS.put("INSPECTION_LEVELS", ai.motoria.inspection.domain.InspectionLevel.class);
        PAIRS.put("INSPECTION_MODES", ai.motoria.inspection.domain.InspectionMode.class);
        PAIRS.put("INSPECTION_STATUSES", ai.motoria.inspection.domain.InspectionStatus.class);
        PAIRS.put("REGISTRY_REQUEST_STATUSES", ai.motoria.vehicle.domain.RegistryRequestStatus.class);
        PAIRS.put("CHARGE_STATUSES", ai.motoria.payment.domain.ChargeStatus.class);
        PAIRS.put("CHARGE_PURPOSES", ai.motoria.common.domain.ChargePurpose.class);
        PAIRS.put("REGISTRY_CHECK_STATUSES", ai.motoria.listing.domain.RegistryCheckStatus.class);
        PAIRS.put("DAMAGE_TYPES", ai.motoria.inspection.domain.DamageType.class);
        PAIRS.put("DAMAGE_SEVERITIES", ai.motoria.inspection.domain.DamageSeverity.class);
        PAIRS.put("VEHICLE_PANELS", ai.motoria.inspection.domain.VehiclePanel.class);
        PAIRS.put("ALERT_CODES", ai.motoria.inspection.domain.AlertCode.class);
        PAIRS.put("ALERT_SEVERITIES", ai.motoria.inspection.domain.AlertSeverity.class);
        PAIRS.put("CERTIFICATION_STATUSES", ai.motoria.certification.domain.CertificationStatus.class);
        PAIRS.put("PARTNER_STATUSES", ai.motoria.partner.domain.PartnerStatus.class);
        PAIRS.put("PARTNER_KINDS", ai.motoria.partner.domain.PartnerKind.class);
        PAIRS.put("TRUST_SEAL_STATUSES", ai.motoria.listing.domain.TrustSealStatus.class);
        PAIRS.put("TRUST_SEAL_SUSPENSION_REASONS", ai.motoria.listing.domain.TrustSealSuspensionReason.class);
        PAIRS.put("VERIFICATION_LEVELS", ai.motoria.verification.domain.VerificationLevel.class);
        PAIRS.put("VERIFICATION_STATUSES", ai.motoria.verification.domain.VerificationStatus.class);
        PAIRS.put("VERIFICATION_VERDICTS", ai.motoria.verification.domain.VerificationVerdict.class);
        PAIRS.put("COVERAGE_PRODUCTS", ai.motoria.coverage.domain.CoverageProduct.class);
        PAIRS.put("COVERAGE_PARTNER_TYPES", ai.motoria.coverage.domain.PartnerType.class);
        PAIRS.put("COVERAGE_REQUEST_STATUSES", ai.motoria.coverage.domain.RequestStatus.class);
        PAIRS.put("CLAIM_STATUSES", ai.motoria.coverage.domain.ClaimStatus.class);
        PAIRS.put("CLAIM_COMPONENTS", ai.motoria.coverage.domain.ClaimComponent.class);
        PAIRS.put("RULE_EVENTS", ai.motoria.coverage.domain.RuleEvent.class);
        PAIRS.put("RULE_MODES", ai.motoria.coverage.domain.RuleMode.class);
        PAIRS.put("INCLUDED_WARRANTY_STATUSES", ai.motoria.coverage.domain.IncludedWarrantyStatus.class);
        PAIRS.put("GARAGE_INSURANCE_STATUSES", ai.motoria.garage.domain.InsuranceStatus.class);
        PAIRS.put("GARAGE_REPORT_KINDS", ai.motoria.garage.domain.GarageReportKind.class);
        PAIRS.put("NOTIFICATION_TYPES", ai.motoria.common.port.NotificationPort.NotificationType.class);
        PAIRS.put("RECONCILIATION_STATUSES", ai.motoria.coverage.domain.ReconciliationStatus.class);
        PAIRS.put("LINE_STATUSES", ai.motoria.coverage.domain.LineStatus.class);
        PAIRS.put("ATTRIBUTION_KINDS", ai.motoria.coverage.domain.AttributionKind.class);
        PAIRS.put("COVERAGE_REQUEST_ORIGINS", ai.motoria.coverage.domain.RequestOrigin.class);
        PAIRS.put("RV_SCOPES", ai.motoria.coverage.domain.RvScope.class);
    }

    /** Values the server creates itself and the portals never send (MediaKind javadoc). */
    private static final Map<String, Set<String>> SERVER_ONLY = Map.of("MEDIA_KINDS", Set.of("REGISTRY_PAGE_IMAGE"));

    @Test
    void everyValueListOfThePortalsMatchesItsEnum() throws IOException {
        String source = Files.readString(TYPES, StandardCharsets.UTF_8);
        StringBuilder differences = new StringBuilder();
        for (Map.Entry<String, Class<? extends Enum<?>>> pair : PAIRS.entrySet()) {
            Matcher list = Pattern.compile("export const " + pair.getKey() + " = \\[(.*?)\\] as const", Pattern.DOTALL)
                    .matcher(source);
            assertTrue(list.find(), "types.ts must declare " + pair.getKey());
            Set<String> portal = new TreeSet<>();
            Matcher value = Pattern.compile("'([A-Z0-9_]+)'").matcher(list.group(1));
            while (value.find()) {
                portal.add(value.group(1));
            }
            Set<String> backend = Arrays.stream(pair.getValue().getEnumConstants()).map(Enum::name)
                    .collect(Collectors.toCollection(TreeSet::new));
            backend.removeAll(SERVER_ONLY.getOrDefault(pair.getKey(), Set.of()));
            if (!portal.equals(backend)) {
                differences.append('\n').append(pair.getKey()).append(" portal=").append(portal)
                        .append(" backend ").append(pair.getValue().getSimpleName()).append('=').append(backend);
            }
        }
        assertEquals("", differences.toString(), "lists out of sync");
    }
}
