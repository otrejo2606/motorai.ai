package ai.motoria.promotion.service;

import ai.motoria.common.port.ListingPromotionSnapshot;
import ai.motoria.promotion.domain.SocialNetwork;
import ai.motoria.promotion.domain.SocialPost;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Text of a social post (add-promocion-redes, design D3): only what the listing already publishes, never the seller,
 * the plate or the VIN. Instagram does not make links clickable, so it points to the profile link too.
 */
public final class SocialCaptionBuilder {

    private SocialCaptionBuilder() {
    }

    public static String build(ListingPromotionSnapshot listing, SocialNetwork network, String listingUrl,
                               String baseHashtags, boolean featured) {
        List<String> lines = new ArrayList<>();
        lines.add("🚗 " + listing.title());
        lines.add("💰 " + SocialLabels.price(listing.price(), listing.currency()));
        String facts = Stream.of(
                        listing.modelYear() == null ? null : String.valueOf(listing.modelYear()),
                        SocialLabels.kilometres(listing.mileage()),
                        SocialLabels.transmission(listing.transmission()),
                        SocialLabels.fuel(listing.fuel()))
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" · "));
        if (!facts.isEmpty()) {
            lines.add("📋 " + facts);
        }
        String province = SocialLabels.province(listing.province());
        if (province != null) {
            lines.add("📍 " + province);
        }
        String certification = SocialLabels.certification(listing.certificationLevel());
        if (certification != null) {
            lines.add("✅ " + certification);
        }
        if (featured) {
            lines.add("⭐ Destacado en Motoria");
        }
        lines.add("");
        if (network == SocialNetwork.INSTAGRAM) {
            lines.add("👉 Enlace en la bio o en " + listingUrl);
        } else {
            lines.add("👉 Míralo en Motoria: " + listingUrl);
        }
        lines.add("");
        lines.add(hashtags(listing, baseHashtags));
        String caption = String.join("\n", lines);
        return caption.length() <= SocialPost.MAX_CAPTION ? caption : caption.substring(0, SocialPost.MAX_CAPTION);
    }

    static String hashtags(ListingPromotionSnapshot listing, String baseHashtags) {
        Set<String> tags = new LinkedHashSet<>();
        if (baseHashtags != null) {
            for (String tag : baseHashtags.split("[\\s,]+")) {
                String clean = tag(tag);
                if (clean != null) {
                    tags.add(clean);
                }
            }
        }
        for (String value : new String[] {listing.brand(), listing.model(),
                listing.brand() == null || listing.model() == null ? null : listing.brand() + listing.model()}) {
            String clean = tag(value);
            if (clean != null) {
                tags.add(clean);
            }
        }
        return String.join(" ", tags);
    }

    /** "#" plus letters and digits only (accents removed), or null when nothing is left. */
    static String tag(String value) {
        if (value == null) {
            return null;
        }
        String plain = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String word = plain.replaceAll("[^A-Za-z0-9]", "");
        if (word.isEmpty()) {
            return null;
        }
        String first = word.substring(0, 1).toUpperCase(Locale.ROOT);
        return "#" + first + word.substring(1);
    }
}
