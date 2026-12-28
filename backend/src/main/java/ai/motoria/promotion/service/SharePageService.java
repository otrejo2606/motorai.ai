package ai.motoria.promotion.service;

import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.port.ListingPromotionSnapshot;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Link preview of a listing for WhatsApp, Facebook, X and the rest (add-promocion-redes, design D1): a tiny HTML page
 * with Open Graph tags, served to crawlers. Only the public data the portal already shows; every value is escaped.
 */
@ApplicationScoped
public class SharePageService {

    private static final List<String> COVER_ORDER = List.of("FRONT", "FRONT_LEFT", "FRONT_RIGHT", "LEFT", "RIGHT",
            "REAR_LEFT", "REAR_RIGHT", "REAR");

    @Inject
    ListingPromotionPort listingPort;

    @Inject
    PromotionSettings settings;

    /** Empty when the listing does not exist or is not published. */
    public Optional<String> listingPage(UUID listingId) {
        return listingPort.find(listingId).filter(ListingPromotionSnapshot::isPublished).map(this::page);
    }

    public String notFoundPage() {
        String home = settings.portalBaseUrl() + "/";
        return html("Motoria", "Este anuncio ya no está disponible. Mirá otros carros en Motoria.", home, null);
    }

    String page(ListingPromotionSnapshot listing) {
        String description = Stream.of(
                        SocialLabels.price(listing.price(), listing.currency()),
                        listing.modelYear() == null ? null : String.valueOf(listing.modelYear()),
                        SocialLabels.kilometres(listing.mileage()),
                        SocialLabels.transmission(listing.transmission()),
                        SocialLabels.province(listing.province()),
                        SocialLabels.certification(listing.certificationLevel()))
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining(" · "));
        return html(listing.title() + " | Motoria", description, settings.listingUrl(listing.listingId()),
                cover(listing));
    }

    static String cover(ListingPromotionSnapshot listing) {
        return COVER_ORDER.stream()
                .flatMap(slot -> listing.photos().stream().filter(photo -> slot.equals(photo.slot())))
                .map(ListingPromotionSnapshot.Photo::publicUrl)
                .filter(Objects::nonNull)
                .filter(url -> url.startsWith("https://") || url.startsWith("http://"))
                .findFirst()
                .orElse(null);
    }

    private static String html(String title, String description, String url, String image) {
        String t = escape(title);
        String d = escape(description);
        String u = escape(url);
        StringBuilder page = new StringBuilder(1024);
        page.append("<!DOCTYPE html>\n<html lang=\"es\"><head><meta charset=\"utf-8\">")
                .append("<title>").append(t).append("</title>")
                .append("<meta name=\"description\" content=\"").append(d).append("\">")
                .append("<link rel=\"canonical\" href=\"").append(u).append("\">")
                .append("<meta property=\"og:site_name\" content=\"Motoria\">")
                .append("<meta property=\"og:type\" content=\"website\">")
                .append("<meta property=\"og:locale\" content=\"es_CR\">")
                .append("<meta property=\"og:title\" content=\"").append(t).append("\">")
                .append("<meta property=\"og:description\" content=\"").append(d).append("\">")
                .append("<meta property=\"og:url\" content=\"").append(u).append("\">");
        if (image != null) {
            String i = escape(image);
            page.append("<meta property=\"og:image\" content=\"").append(i).append("\">")
                    .append("<meta name=\"twitter:card\" content=\"summary_large_image\">")
                    .append("<meta name=\"twitter:image\" content=\"").append(i).append("\">");
        } else {
            page.append("<meta name=\"twitter:card\" content=\"summary\">");
        }
        page.append("<meta name=\"twitter:title\" content=\"").append(t).append("\">")
                .append("<meta name=\"twitter:description\" content=\"").append(d).append("\">")
                .append("<meta http-equiv=\"refresh\" content=\"0;url=").append(u).append("\">")
                .append("</head><body><p><a href=\"").append(u).append("\">").append(t).append("</a></p>")
                .append("<p>").append(d).append("</p></body></html>\n");
        return page.toString();
    }

    static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (char c : value.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> {
                    if (c >= 0x20 || c == '\t') {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
