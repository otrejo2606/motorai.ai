package ai.motoria.parts.domain;

import java.math.BigDecimal;

/**
 * «Precio por 4 instaladas» (add-marketplace-accesorios, tires only). With installation at the store: 4 tires, the installation of
 * each and the alignment and balancing of the car. Otherwise 4 tires plus the reference estimate of installation and
 * alignment at a partner workshop (configuration), shown as such.
 */
public final class OfferPricing {

    public static final int SET = 4;

    /** STORE: installed and aligned at the store; PARTNER_ESTIMATE: plus the estimate of a partner workshop. */
    public enum Mode {
        STORE,
        PARTNER_ESTIMATE
    }

    public record SetPrice(BigDecimal amount, Mode mode) {
    }

    private OfferPricing() {
    }

    public static SetPrice installedSet(PartOffer offer, BigDecimal partnerInstallEstimate) {
        BigDecimal tires = offer.getPrice().multiply(BigDecimal.valueOf(SET));
        if (offer.isInstallAtStore()) {
            return new SetPrice(tires.add(offer.getInstallPrice().multiply(BigDecimal.valueOf(SET)))
                    .add(offer.getAlignmentPrice()), Mode.STORE);
        }
        return new SetPrice(tires.add(partnerInstallEstimate), Mode.PARTNER_ESTIMATE);
    }
}
