package ai.motoria.highend.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Extended checklist of a premium vehicle or specialist inspection of a classic (add-gama-alta-coleccion), done at an
 * allied workshop and registered by the backoffice. It adds to the certification of the inspection module (whose
 * inspection it may cite): only a current one shows «Inspección extendida» on the listing.
 */
@Entity
@Table(name = "extended_inspection", schema = "highend")
public class ExtendedInspection extends AuditableEntity {

    public static final int MAX_ITEMS = 40;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20)
    private InspectionKind kind;

    @Column(name = "partner_id")
    private UUID partnerId;

    @Column(name = "partner_name", nullable = false, length = 160)
    private String partnerName;

    @Column(name = "inspected_on", nullable = false)
    private LocalDate inspectedOn;

    @Column(name = "points_checked", nullable = false)
    private int pointsChecked;

    @Column(name = "summary", length = 500)
    private String summary;

    /** Inspection of the inspection module this one extends, when there is one. */
    @Column(name = "inspection_id")
    private UUID inspectionId;

    /** Highlighted points: {"label", "outcome" (OK, WARN, FAIL), "note"}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "items", nullable = false, columnDefinition = "jsonb")
    private List<Map<String, String>> items = new ArrayList<>();

    protected ExtendedInspection() {
    }

    public record Item(String label, ItemOutcome outcome, String note) {
    }

    public static ExtendedInspection record(UUID listingId, InspectionKind kind, UUID partnerId, String partnerName,
                                            LocalDate inspectedOn, int pointsChecked, String summary,
                                            UUID inspectionId, List<Item> items) {
        if (items.size() > MAX_ITEMS) {
            throw new IllegalArgumentException("At most " + MAX_ITEMS + " highlighted points");
        }
        ExtendedInspection inspection = new ExtendedInspection();
        inspection.id = UUID.randomUUID();
        inspection.listingId = listingId;
        inspection.kind = kind;
        inspection.partnerId = partnerId;
        inspection.partnerName = partnerName.strip();
        inspection.inspectedOn = inspectedOn;
        inspection.pointsChecked = pointsChecked;
        inspection.summary = summary == null || summary.isBlank() ? null : summary.strip();
        inspection.inspectionId = inspectionId;
        for (Item item : items) {
            Map<String, String> stored = new LinkedHashMap<>();
            stored.put("label", item.label().strip());
            stored.put("outcome", item.outcome().name());
            if (item.note() != null && !item.note().isBlank()) {
                stored.put("note", item.note().strip());
            }
            inspection.items.add(stored);
        }
        return inspection;
    }

    /** Current while it is not older than the validity of the settings. */
    public boolean currentOn(LocalDate today, int validDays) {
        return !inspectedOn.isAfter(today) && !inspectedOn.plusDays(validDays).isBefore(today);
    }

    public List<Item> itemList() {
        return items.stream().map(stored -> new Item(stored.get("label"),
                ItemOutcome.valueOf(stored.getOrDefault("outcome", "OK")), stored.get("note"))).toList();
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public InspectionKind getKind() {
        return kind;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public String getPartnerName() {
        return partnerName;
    }

    public LocalDate getInspectedOn() {
        return inspectedOn;
    }

    public int getPointsChecked() {
        return pointsChecked;
    }

    public String getSummary() {
        return summary;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }
}
