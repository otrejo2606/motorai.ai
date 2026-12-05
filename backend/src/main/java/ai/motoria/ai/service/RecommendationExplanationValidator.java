package ai.motoria.ai.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Validation of the explanation written by the language model (add-comparador-precio, design D7, contract
 * {@code recommendation-explanation-v1}). The model may only word the reasons it received; anything else discards the
 * whole answer and the service falls back to the fixed texts. An answer is valid only when:
 * <ul>
 *     <li>it is one JSON object with a non-blank {@code summary} and an {@code items} list with exactly one entry per
 *     recommendation, in the same order and with the same {@code ref} (the order cannot change);</li>
 *     <li>every text is non-blank and at most {@link #MAX_TEXT} characters;</li>
 *     <li>no text mentions a ref that was not delivered, and an item text does not mention another item's ref, brand
 *     or model (no attribution to the wrong listing);</li>
 *     <li>every number in the texts is one of the numbers delivered (year, km, price, budget, rank): no new figures;</li>
 *     <li>no text talks about paid or featured placement, links or contact data: the "sponsored" label is shown by
 *     the portal, never by the model.</li>
 * </ul>
 */
public final class RecommendationExplanationValidator {

    public static final int MAX_TEXT = 500;

    /** Lower-case fragments the model must not write. */
    static final List<String> FORBIDDEN = List.of("patrocin", "sponsor", "destacad", "featured", "promocionad",
            "promoted", "publicidad", "advert", "http", "www.", "@");

    /** What the model received about one recommendation. */
    public record ItemFacts(String ref, String brand, String model, Set<String> numbers) {

        public ItemFacts {
            numbers = numbers == null ? Set.of() : Set.copyOf(numbers);
        }
    }

    /** Validated texts, one per recommendation in order. */
    public record Explanation(String summary, List<String> texts) {
    }

    /** Outcome: the explanation when valid, otherwise the first failure code. */
    public record Result(Explanation explanation, String failure) {

        public boolean valid() {
            return explanation != null;
        }

        static Result fail(String failure) {
            return new Result(null, failure);
        }
    }

    private final ObjectMapper objectMapper;

    public RecommendationExplanationValidator(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper);
    }

    /**
     * @param extraNumbers numbers delivered outside the items (budget)
     */
    public Result validate(String content, List<ItemFacts> items, Set<String> extraNumbers) {
        if (content == null || content.isBlank()) {
            return Result.fail("EMPTY");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(content.trim());
        } catch (JsonProcessingException exception) {
            return Result.fail("NOT_JSON");
        }
        if (root == null || !root.isObject()) {
            return Result.fail("NOT_OBJECT");
        }
        JsonNode summaryNode = root.path("summary");
        JsonNode itemsNode = root.path("items");
        if (!summaryNode.isTextual() || !itemsNode.isArray()) {
            return Result.fail("SCHEMA");
        }
        if (itemsNode.size() != items.size()) {
            return Result.fail("ITEM_COUNT");
        }
        Set<String> refs = new HashSet<>();
        Set<String> allowedNumbers = new HashSet<>();
        if (extraNumbers != null) {
            extraNumbers.forEach(number -> allowedNumbers.add(digits(number)));
        }
        for (ItemFacts item : items) {
            refs.add(item.ref());
            item.numbers().forEach(number -> allowedNumbers.add(digits(number)));
        }

        String summary = summaryNode.asText().trim();
        String summaryFailure = checkText(summary, refs, allowedNumbers);
        if (summaryFailure != null) {
            return Result.fail("SUMMARY_" + summaryFailure);
        }
        List<String> texts = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            ItemFacts expected = items.get(index);
            JsonNode node = itemsNode.get(index);
            if (node == null || !node.isObject() || !node.path("ref").isTextual() || !node.path("text").isTextual()) {
                return Result.fail("ITEM_SCHEMA");
            }
            if (!expected.ref().equals(node.path("ref").asText())) {
                return Result.fail("ORDER_CHANGED");
            }
            String text = node.path("text").asText().trim();
            String failure = checkText(text, Set.of(expected.ref()), allowedNumbers);
            if (failure != null) {
                return Result.fail("ITEM_" + failure);
            }
            for (ItemFacts other : items) {
                if (other != expected && mentionsOther(text, expected, other)) {
                    return Result.fail("ITEM_OTHER_LISTING");
                }
            }
            texts.add(text);
        }
        return new Result(new Explanation(summary, texts), null);
    }

    /**
     * @return null when the text is acceptable, otherwise the failure code
     */
    static String checkText(String text, Set<String> allowedRefs, Set<String> allowedNumbers) {
        if (text.isEmpty()) {
            return "BLANK";
        }
        if (text.length() > MAX_TEXT) {
            return "TOO_LONG";
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String forbidden : FORBIDDEN) {
            if (lower.contains(forbidden)) {
                return "FORBIDDEN_WORD";
            }
        }
        for (String token : words(text)) {
            if (token.matches("L[0-9]+") && !allowedRefs.contains(token)) {
                return "UNKNOWN_REF";
            }
        }
        for (String number : numbers(text)) {
            if (!allowedNumbers.contains(number)) {
                return "NEW_NUMBER";
            }
        }
        return null;
    }

    /**
     * True when {@code text}, written for {@code own}, names the ref, or the brand and model, of {@code other}. A brand
     * or model shared with {@code own} is not a mention of the other listing.
     */
    static boolean mentionsOther(String text, ItemFacts own, ItemFacts other) {
        List<String> words = words(text.toLowerCase(Locale.ROOT));
        if (words(text).contains(other.ref())) {
            return true;
        }
        List<String> otherModel = words(lower(other.model()));
        List<String> ownModel = words(lower(own.model()));
        if (!otherModel.isEmpty() && !otherModel.equals(ownModel) && words.containsAll(otherModel)) {
            return true;
        }
        List<String> otherBrand = words(lower(other.brand()));
        List<String> ownBrand = words(lower(own.brand()));
        return !otherBrand.isEmpty() && !otherBrand.equals(ownBrand) && words.containsAll(otherBrand);
    }

    /** Words made of letters and digits, in order. */
    static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        if (text == null) {
            return words;
        }
        StringBuilder current = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (Character.isLetterOrDigit(character)) {
                current.append(character);
            } else if (current.length() > 0) {
                words.add(current.toString());
                current.setLength(0);
            }
        }
        if (current.length() > 0) {
            words.add(current.toString());
        }
        return words;
    }

    /**
     * Numbers written in the text, with thousands separators removed: a run of digits that may contain a dot, a comma
     * or a space between two digits ("4.500.000", "4 500 000" and "4500000" are the same number). A number that is part
     * of a ref (L2) is not counted.
     */
    static List<String> numbers(String text) {
        List<String> numbers = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            boolean digit = character >= '0' && character <= '9';
            if (digit) {
                if (current.length() == 0 && index > 0 && Character.isLetter(text.charAt(index - 1))) {
                    // Part of a word such as L2 or a model code; skip the whole run.
                    while (index + 1 < text.length() && Character.isLetterOrDigit(text.charAt(index + 1))) {
                        index++;
                    }
                    continue;
                }
                current.append(character);
                continue;
            }
            boolean separator = character == '.' || character == ',' || character == ' ' || character == (char) 0xA0
                    || character == (char) 0x202F;
            boolean betweenDigits = current.length() > 0 && index + 1 < text.length()
                    && text.charAt(index + 1) >= '0' && text.charAt(index + 1) <= '9';
            if (separator && betweenDigits) {
                continue;
            }
            if (current.length() > 0) {
                numbers.add(current.toString());
                current.setLength(0);
            }
        }
        if (current.length() > 0) {
            numbers.add(current.toString());
        }
        return numbers;
    }

    static String digits(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder digits = new StringBuilder();
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character >= '0' && character <= '9') {
                digits.append(character);
            }
        }
        return digits.toString();
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
