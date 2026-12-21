package ai.motoria.promotion.service;

import ai.motoria.common.port.ListingPromotionSnapshot;
import ai.motoria.promotion.domain.VideoSpec;
import ai.motoria.promotion.domain.VideoSpec.Item;
import ai.motoria.promotion.domain.VideoSpec.Scene;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * First script of each kind of video (add-videos-redes). The texts are in Spanish for Costa Rica and say what Motoria
 * lets the buyer do, never what is guaranteed about the car. The backoffice can then rewrite what the voice says and the
 * subtitle of each scene.
 */
final class SocialVideoScripts {

    static final int MAX_SAY = 400;
    static final int MAX_CAPTION = 120;
    private static final Set<String> FRONT_SLOTS = Set.of("FRONT_LEFT", "FRONT", "FRONT_RIGHT");

    private SocialVideoScripts() {
    }

    static VideoSpec listing(ListingPromotionSnapshot listing, String site) {
        ListingPromotionSnapshot.Photo photo = listing.photos().stream()
                .filter(p -> p.publicUrl() != null && FRONT_SLOTS.contains(p.slot())).findFirst()
                .or(() -> listing.photos().stream().filter(p -> p.publicUrl() != null).findFirst())
                .orElseThrow(() -> new IllegalStateException("The listing has no public photo"));
        String name = listing.title() != null && !listing.title().isBlank() ? listing.title().strip()
                : Stream.of(listing.brand(), listing.model(), listing.modelYear() == null ? null : listing.modelYear().toString())
                .filter(Objects::nonNull).collect(Collectors.joining(" "));
        String province = SocialLabels.province(listing.province());
        String badge = SocialLabels.certification(listing.certificationLevel());
        String transmission = SocialLabels.transmission(listing.transmission());
        String meta = Stream.of(listing.modelYear() == null ? null : listing.modelYear().toString(),
                        SocialLabels.kilometres(listing.mileage()),
                        transmission == null ? null : transmission.toLowerCase(Locale.ROOT), province)
                .filter(Objects::nonNull).collect(Collectors.joining(" · "));
        String price = SocialLabels.price(listing.price(), listing.currency());
        String tag = "Carro de la semana";
        List<Scene> scenes = List.of(
                new Scene("hook", 3.5, "center", true, tag, "¿Busca un carro usado <em>sin sorpresas</em>?",
                        "Le muestro el carro de la semana.",
                        "¿Busca un carro usado sin sorpresas? Le muestro el carro de la semana.",
                        null, null, null, null, null, null, null, null),
                new Scene("car", 6, "corner", false, tag, null,
                        province == null ? name + "." : name + ", en " + province + ".",
                        name + (province == null ? "" : ", en " + province) + ", por "
                                + spokenPrice(listing.price(), listing.currency()) + "." + (badge == null ? "" : " " + badge + "."),
                        photo.mediaId(), name, price, meta, badge, null, null, null),
                new Scene("checks", 6.5, "corner", false, "Compre con evidencia", "Conozca el carro <em>antes de comprarlo</em>",
                        "Así compra sin sorpresas.",
                        "En Motoria conoce el carro antes de comprarlo: Registro Nacional, carrocería con inteligencia "
                                + "artificial y mecánica en un taller aliado. Con las tres al día, lleva el sello Motoria Trust Verified.",
                        null, null, null, null, null, List.of(
                        new Item("Registro Nacional", "Gravámenes y titularidad"),
                        new Item("Carrocería con IA", "Fotos guiadas, revisadas por una persona"),
                        new Item("Mecánica en taller aliado", "Informe con fecha"),
                        new Item("Sello Motoria Trust Verified", "Las tres revisiones vigentes")), null, null),
                new Scene("cta", 4.5, "low", true, "Motoria", "Encuéntrelo <em>en</em>", "Sígame para ver más carros.",
                        "Encuéntrelo en " + site + ". Sígame para ver el carro de la semana.",
                        null, null, null, null, null, null, site, "Cotice el seguro y compare el financiamiento."));
        String brandTag = listing.brand() == null ? "Carro" : listing.brand().replaceAll("[^\\p{L}\\p{N}]", "");
        List<String> tags = List.of("#CarrosCostaRica", "#CarrosUsados", "#CostaRica", "#" + brandTag, "#Motoria");
        String post = name + " · " + price + (province == null ? "" : " · " + province) + ". Véalo en " + site + ".";
        return new VideoSpec(tag, post, tags, scenes);
    }

    static VideoSpec tips(String site) {
        String tag = "Consejo Motoria";
        List<Scene> scenes = List.of(
                new Scene("hook", 3.5, "center", true, tag, "3 cosas antes de <em>comprar un usado</em>",
                        "Guarde este video.",
                        "Tres cosas que debe revisar antes de comprar un carro usado. Guarde este video.",
                        null, null, null, null, null, null, null, null),
                new Scene("tips", 9, "corner", false, tag, "Antes de <em>pagar</em>", "Si algo no cuadra, no pague.",
                        "Uno: que la placa no tenga gravámenes; consúltelo en el Registro Nacional. Dos: marchamo y "
                                + "revisión técnica al día. Tres: una inspección mecánica antes de pagar.",
                        null, null, null, null, null, List.of(
                        new Item("Que la placa no tenga gravámenes", "Consulte el Registro Nacional"),
                        new Item("Marchamo y RTV al día", "Si no, usted paga lo atrasado"),
                        new Item("Una inspección mecánica", "Con fotos e IA, o en un taller")), null, null),
                new Scene("cta", 4.5, "low", true, "Motoria", "Todo esto <em>en un solo lugar</em>",
                        "Sígame para más consejos.",
                        "En " + site + " lo revisa todo en un solo lugar. Sígame para más consejos.",
                        null, null, null, null, null, null, site, "Conozca el carro antes de comprarlo."));
        List<String> tags = List.of("#CarrosCostaRica", "#ConsejosAutos", "#CarrosUsados", "#CostaRica", "#Motoria");
        String post = "3 cosas que debe revisar antes de comprar un carro usado en Costa Rica. " + site;
        return new VideoSpec(tag, post, tags, scenes);
    }

    /** Suggested text per network: the same video goes to TikTok, Instagram and Facebook Reels and YouTube Shorts. */
    static String postFor(VideoSpec spec, String network) {
        List<String> tags = new ArrayList<>(spec.tags());
        switch (network) {
            case "TIKTOK" -> tags.add("#ParaTi");
            case "INSTAGRAM" -> tags.add("#Reels");
            case "YOUTUBE" -> tags.add(0, "#Shorts");
            default -> { }
        }
        int limit = "FACEBOOK".equals(network) ? 3 : tags.size();
        return spec.post() + "\n\n" + String.join(" ", tags.subList(0, Math.min(limit, tags.size())));
    }

    /** «23,9 millones de colones»: how a person says a price. */
    static String spokenPrice(BigDecimal amount, String currency) {
        if (amount == null) {
            return "precio a consultar";
        }
        String unit = "USD".equals(currency) ? "dólares" : "colones";
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.ROOT);
        symbols.setDecimalSeparator(',');
        symbols.setGroupingSeparator(' ');
        if (amount.compareTo(BigDecimal.valueOf(1_000_000)) >= 0) {
            BigDecimal millions = amount.divide(BigDecimal.valueOf(1_000_000), 1, RoundingMode.HALF_UP);
            return new DecimalFormat("#,##0.#", symbols).format(millions) + " millones de " + unit;
        }
        return new DecimalFormat("#,##0", symbols).format(amount.setScale(0, RoundingMode.HALF_UP)) + " " + unit;
    }
}
