package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Implemented by {@code listing} (add-plan-maestro-comercial D1): finds a listing by its short public code «MOT-2587».
 * The WhatsApp assistant uses it to tie a «Pedir verificación» message to the listing and offer the verification with
 * the plate already known; the verification order uses it so a buyer never has to type (nor see before ordering) the
 * plate of a listing.
 */
public interface ListingCodePort {

    /** «MOT-» followed only by digits; codes of partner requests (MOT-XXXXX) always carry a letter. */
    Pattern CODE = Pattern.compile("^MOT-[0-9]{4,10}$");

    static boolean isListingCode(String code) {
        return code != null && CODE.matcher(code).matches();
    }

    Optional<ListingRef> findByCode(String code);

    /** The same view by id (the assisted sale copies code, name, kind of seller and plate into its request). */
    Optional<ListingRef> findById(UUID listingId);

    /**
     * @param name   title, or brand, model and year
     * @param plate  plate of the vehicle; null when the registry does not have it. Never shown to the public.
     * @param dealer the seller publishes as an agency (SellerKind DEALER)
     */
    record ListingRef(UUID id, String code, String name, String plate, boolean published, Integer plateLastDigit,
                      UUID sellerId, boolean dealer) {
    }
}
