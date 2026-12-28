package ai.motoria.notary.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Word diff between two versions of a draft (add-modulo-notarios D8), by longest common subsequence over words and
 * spaces. Pure; long texts fall back to a paragraph diff to bound the work.
 */
public final class TextDiff {

    public enum Op { SAME, ADDED, REMOVED }

    public record Part(Op op, String text) {
    }

    private static final Pattern TOKEN = Pattern.compile("\\s+|[^\\s]+");
    private static final int MAX_CELLS = 4_000_000;

    private TextDiff() {
    }

    public static List<Part> diff(String before, String after) {
        List<String> a = tokens(before == null ? "" : before);
        List<String> b = tokens(after == null ? "" : after);
        if ((long) a.size() * b.size() > MAX_CELLS) {
            a = List.of((before == null ? "" : before).split("(?<=\n)"));
            b = List.of((after == null ? "" : after).split("(?<=\n)"));
        }
        int[][] lcs = new int[a.size() + 1][b.size() + 1];
        for (int i = a.size() - 1; i >= 0; i--) {
            for (int j = b.size() - 1; j >= 0; j--) {
                lcs[i][j] = a.get(i).equals(b.get(j)) ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        List<Part> parts = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < a.size() && j < b.size()) {
            if (a.get(i).equals(b.get(j))) {
                add(parts, Op.SAME, a.get(i));
                i++;
                j++;
            } else if (lcs[i + 1][j] >= lcs[i][j + 1]) {
                add(parts, Op.REMOVED, a.get(i++));
            } else {
                add(parts, Op.ADDED, b.get(j++));
            }
        }
        while (i < a.size()) {
            add(parts, Op.REMOVED, a.get(i++));
        }
        while (j < b.size()) {
            add(parts, Op.ADDED, b.get(j++));
        }
        return parts;
    }

    /** Whether anything changed. */
    public static boolean changed(List<Part> parts) {
        return parts.stream().anyMatch(part -> part.op() != Op.SAME);
    }

    private static List<String> tokens(String text) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(text);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }
        return tokens;
    }

    private static void add(List<Part> parts, Op op, String text) {
        if (!parts.isEmpty() && parts.get(parts.size() - 1).op() == op) {
            Part last = parts.remove(parts.size() - 1);
            parts.add(new Part(op, last.text() + text));
        } else {
            parts.add(new Part(op, text));
        }
    }
}
