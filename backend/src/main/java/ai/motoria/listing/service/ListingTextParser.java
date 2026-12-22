package ai.motoria.listing.service;

import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.Transmission;
import ai.motoria.listing.dto.ListingImportViews.ParsedListing;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a listing pasted from another site or a chat (add-captacion-mercado D6). Text only: links are never opened
 * (no scraping); they are removed and reported. Everything read is a suggestion the seller confirms in the form.
 */
public final class ListingTextParser {

    static final int MAX_DESCRIPTION = 1024;
    static final List<String> BRANDS = List.of(
            "Toyota", "Nissan", "Hyundai", "Kia", "Honda", "Mitsubishi", "Suzuki", "Mazda", "Chevrolet", "Ford",
            "Volkswagen", "BMW", "Mercedes-Benz", "Mercedes", "Audi", "Subaru", "Isuzu", "Jeep", "Land Rover", "Lexus",
            "Peugeot", "Renault", "Daihatsu", "Dodge", "RAM", "Volvo", "Mini", "Porsche", "Jaguar", "Chery", "Geely",
            "BYD", "JAC", "Great Wall", "Changan", "MG", "Haval", "Fiat", "Citroën", "Citroen", "SsangYong", "Tesla",
            "Yamaha", "Kawasaki", "Bajaj", "Hino", "Freightliner", "International", "Kenworth");

    private static final PolicyFactory PLAIN_TEXT = new HtmlPolicyBuilder().toFactory();
    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+");
    private static final Pattern YEAR = Pattern.compile("(?<!\\d)(?<!\\d[.,])(19[5-9]\\d|20[0-4]\\d)(?!\\d)(?![.,]\\d)");
    // Every quantifier over the pasted text is bounded (audit B3): a long run of digits, separators or spaces costs
    // a constant amount of work per position instead of backtracking over the whole run (ReDoS).
    private static final Pattern MILLIONS = Pattern.compile(
            "(?i)(₡|\\$|usd|us\\$)?\\s{0,3}(\\d{1,3}(?:[.,]\\d{1,3})?)\\s{0,3}(millones|millon|millón|mill|m)\\b");
    private static final Pattern MONEY = Pattern.compile(
            "(?i)(₡|¢|\\$|usd|us\\$|crc|colones|precio[:\\s]{0,3})\\s{0,3}(\\d{1,3}(?:[.,\\s]\\d{3}){1,5}|\\d{4,12})(?:\\s{0,3}(colones|dólares|dolares|usd))?");
    private static final Pattern MONEY_SUFFIX = Pattern.compile(
            "(?i)(\\d{1,3}(?:[.,\\s]\\d{3}){1,5}|\\d{4,12})\\s{0,3}(colones|dólares|dolares|usd|crc)");
    private static final Pattern MILEAGE = Pattern.compile(
            "(?i)(\\d{1,3}(?:[.,\\s]\\d{3}){1,3}|\\d{1,7})\\s{0,3}(mil\\s{1,3})?(km|kms|kilómetros|kilometros|kilometraje|millas|mi)\\b");
    private static final Pattern MILEAGE_LABEL = Pattern.compile(
            "(?i)(kilometraje|km)[:\\s]{1,5}(\\d{1,3}(?:[.,\\s]\\d{3}){1,3}|\\d{1,7})");

    private ListingTextParser() {
    }

    public static ParsedListing parse(String raw) {
        List<String> warnings = new ArrayList<>();
        String text = raw == null ? "" : raw.replace(' ', ' ');
        if (URL.matcher(text).find()) {
            warnings.add("URL_IGNORED");
            text = URL.matcher(text).replaceAll(" ");
        }
        text = PLAIN_TEXT.sanitize(text).replace("&amp;", "&").replace("&#43;", "+").replace("&#64;", "@")
                .replace("&#39;", "'").replace("&quot;", "\"");
        String folded = fold(text);

        String brand = brand(text, folded);
        String model = brand == null ? null : model(text, brand);
        Integer year = year(text);
        Object[] money = price(text);
        BigDecimal price = (BigDecimal) money[0];
        String currency = (String) money[1];
        Integer mileage = mileage(text);

        if (brand == null) {
            warnings.add("BRAND_NOT_FOUND");
        }
        if (year == null) {
            warnings.add("YEAR_NOT_FOUND");
        }
        if (price == null) {
            warnings.add("PRICE_NOT_FOUND");
        }
        if (mileage == null) {
            warnings.add("MILEAGE_NOT_FOUND");
        }

        String title = title(brand, model, year);
        String description = text.replaceAll("[ \\t]+", " ").replaceAll("\\n{3,}", "\n\n").trim();
        if (description.length() > MAX_DESCRIPTION) {
            description = description.substring(0, MAX_DESCRIPTION).trim();
        }
        return new ParsedListing(brand, model, year, price, currency, mileage, transmission(folded), fuel(folded),
                province(folded), negotiable(folded), title, description.isEmpty() ? null : description, warnings);
    }

    static String brand(String text, String folded) {
        int best = Integer.MAX_VALUE;
        String found = null;
        for (String brand : BRANDS) {
            Matcher matcher = Pattern.compile("(?<![a-z])" + Pattern.quote(fold(brand)) + "(?![a-z])").matcher(folded);
            if (matcher.find() && matcher.start() < best) {
                best = matcher.start();
                found = brand;
            }
        }
        if (found == null) {
            return null;
        }
        return switch (found) {
            case "Mercedes" -> "Mercedes-Benz";
            case "Citroen" -> "Citroën";
            default -> found;
        };
    }

    static String model(String text, String brand) {
        String search = brand.equals("Mercedes-Benz") ? "Mercedes(?:[- ]Benz)?" : Pattern.quote(brand)
                .replace("ë", "[eë]");
        Matcher matcher = Pattern.compile("(?iu)" + search + "\\s{1,5}([\\p{L}\\d][\\p{L}\\d-]{0,20})(\\s{1,5}[\\p{L}\\d][\\p{L}\\d-]{0,12})?")
                .matcher(text);
        if (!matcher.find()) {
            return null;
        }
        String first = matcher.group(1);
        if (YEAR.matcher(first).matches()) {
            return null;
        }
        String second = matcher.group(2) == null ? null : matcher.group(2).trim();
        // Keep a short second word only when it looks like part of the model ("Land Cruiser", "CR-V EX", "Rav4 XLE").
        if (second != null && !YEAR.matcher(second).matches() && second.length() <= 4
                && second.equals(second.toUpperCase(Locale.ROOT)) && !second.matches("\\d+")) {
            return first + " " + second;
        }
        return first;
    }

    static Integer year(String text) {
        int max = Year.now().getValue() + 1;
        Matcher matcher = YEAR.matcher(text);
        while (matcher.find()) {
            int year = Integer.parseInt(matcher.group(1));
            if (year <= max) {
                return year;
            }
        }
        return null;
    }

    /** @return {price, currency} */
    static Object[] price(String text) {
        Matcher millions = MILLIONS.matcher(text);
        while (millions.find()) {
            String symbol = millions.group(1);
            BigDecimal value = new BigDecimal(millions.group(2).replace(',', '.'))
                    .multiply(BigDecimal.valueOf(1_000_000)).setScale(0, RoundingMode.HALF_UP);
            if (value.signum() > 0) {
                return new Object[]{value, isDollar(symbol, null) ? "USD" : "CRC"};
            }
        }
        Matcher money = MONEY.matcher(text);
        while (money.find()) {
            BigDecimal value = digits(money.group(2));
            if (value != null && value.compareTo(BigDecimal.valueOf(500)) >= 0) {
                return new Object[]{value, isDollar(money.group(1), money.group(3)) ? "USD" : "CRC"};
            }
        }
        Matcher suffix = MONEY_SUFFIX.matcher(text);
        while (suffix.find()) {
            BigDecimal value = digits(suffix.group(1));
            if (value != null && value.compareTo(BigDecimal.valueOf(500)) >= 0) {
                return new Object[]{value, isDollar(null, suffix.group(2)) ? "USD" : "CRC"};
            }
        }
        return new Object[]{null, null};
    }

    static Integer mileage(String text) {
        Matcher matcher = MILEAGE.matcher(text);
        while (matcher.find()) {
            BigDecimal value = digits(matcher.group(1));
            if (value == null) {
                continue;
            }
            if (matcher.group(2) != null) {
                value = value.multiply(BigDecimal.valueOf(1000));
            }
            String unit = matcher.group(3).toLowerCase(Locale.ROOT);
            if (unit.equals("millas") || unit.equals("mi")) {
                value = value.multiply(new BigDecimal("1.609")).setScale(0, RoundingMode.HALF_UP);
            }
            if (value.compareTo(BigDecimal.valueOf(2_000_000)) <= 0) {
                return value.intValue();
            }
        }
        Matcher label = MILEAGE_LABEL.matcher(text);
        if (label.find()) {
            BigDecimal value = digits(label.group(2));
            if (value != null && value.compareTo(BigDecimal.valueOf(2_000_000)) <= 0) {
                return value.intValue();
            }
        }
        return null;
    }

    static Transmission transmission(String folded) {
        if (folded.matches("(?s).*\\b(cvt)\\b.*")) {
            return Transmission.CVT;
        }
        if (folded.matches("(?s).*\\b(automatic[oa]|automatico|automatica|aut\\.|tiptronic)\\b.*")
                || folded.contains("automatic")) {
            return Transmission.AUTOMATIC;
        }
        if (folded.matches("(?s).*\\b(manual|estandar|standard|de cambios)\\b.*")) {
            return Transmission.MANUAL;
        }
        return null;
    }

    static Fuel fuel(String folded) {
        if (folded.contains("hibrido enchufable") || folded.contains("plug-in") || folded.contains("phev")) {
            return Fuel.PLUG_IN_HYBRID;
        }
        if (folded.contains("hibrid") || folded.contains("hybrid")) {
            return Fuel.HYBRID;
        }
        if (folded.matches("(?s).*\\b(electrico|100% electrico|ev)\\b.*")) {
            return Fuel.ELECTRIC;
        }
        if (folded.contains("diesel") || folded.contains("turbo diesel")) {
            return Fuel.DIESEL;
        }
        if (folded.contains("gasolina")) {
            return Fuel.GASOLINE;
        }
        return null;
    }

    static Province province(String folded) {
        String[][] names = {
                {"san jose", "SAN_JOSE"}, {"alajuela", "ALAJUELA"}, {"cartago", "CARTAGO"}, {"heredia", "HEREDIA"},
                {"guanacaste", "GUANACASTE"}, {"liberia", "GUANACASTE"}, {"puntarenas", "PUNTARENAS"},
                {"limon", "LIMON"}, {"escazu", "SAN_JOSE"}, {"santa ana", "SAN_JOSE"}, {"desamparados", "SAN_JOSE"},
                {"grecia", "ALAJUELA"}, {"san carlos", "ALAJUELA"}, {"perez zeledon", "SAN_JOSE"}};
        int best = Integer.MAX_VALUE;
        Province found = null;
        for (String[] name : names) {
            Matcher matcher = Pattern.compile("\\b" + name[0] + "\\b").matcher(folded);
            if (matcher.find() && matcher.start() < best) {
                best = matcher.start();
                found = Province.valueOf(name[1]);
            }
        }
        return found;
    }

    static Boolean negotiable(String folded) {
        if (folded.contains("no negociable") || folded.contains("precio fijo") || folded.contains("no se negocia")) {
            return false;
        }
        if (folded.contains("negociable") || folded.contains("conversable") || folded.contains("se escuchan ofertas")
                || folded.contains("escucho ofertas")) {
            return true;
        }
        return null;
    }

    private static String title(String brand, String model, Integer year) {
        if (brand == null) {
            return null;
        }
        StringBuilder title = new StringBuilder(brand);
        if (model != null) {
            title.append(' ').append(model);
        }
        if (year != null) {
            title.append(' ').append(year);
        }
        return title.toString();
    }

    private static boolean isDollar(String symbol, String word) {
        String s = symbol == null ? "" : symbol.toLowerCase(Locale.ROOT);
        String w = word == null ? "" : fold(word);
        return s.contains("$") || s.contains("usd") || w.contains("dolar") || w.equals("usd");
    }

    private static BigDecimal digits(String value) {
        String clean = value.replaceAll("[.,\\s]", "");
        if (clean.isEmpty() || clean.length() > 12) {
            return null;
        }
        return new BigDecimal(clean);
    }

    static String fold(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
