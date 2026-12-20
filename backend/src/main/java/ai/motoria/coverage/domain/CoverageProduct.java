package ai.motoria.coverage.domain;

/** The three products a buyer can ask a partner for (add-respaldo-aliados, design D2). */
public enum CoverageProduct {
    INSURANCE,
    WARRANTY,
    FINANCING;

    public PartnerType partnerType() {
        return switch (this) {
            case INSURANCE -> PartnerType.INSURER;
            case WARRANTY -> PartnerType.WARRANTY_PROVIDER;
            case FINANCING -> PartnerType.BANK;
        };
    }
}
