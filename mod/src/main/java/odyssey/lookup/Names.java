package odyssey.lookup;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import odyssey.lookup.Catalogue.Kind;

public final class Names {
    public static final int UNKNOWN = -1;
    private final Map<String, Integer> ids = new HashMap<>();
    private final int[] same;
    private int longest;

    Names(Catalogue all) {
        same = new int[all.size()];
        for (int id = 0; id < same.length; id++) {
            String name = clean(all.name(id));
            ids.merge(name, id, (old, next) -> all.kind(next).ordinal() < all.kind(old).ordinal() ? next : old);
            longest = Math.max(longest, words(name).length);
        }
        for (int id = 0; id < same.length; id++) same[id] = ids.get(clean(all.name(id)));
    }

    public int same(int id) { return same[id]; }

    public int find(String shown) {
        String text = clean(shown);
        Integer whole = ids.get(text);
        if (whole != null) return whole;
        String[] words = words(text);
        for (int size = Math.min(longest, words.length); size > 0; size--)
            for (int from = 0; from + size <= words.length; from++) {
                String part = String.join(" ", Arrays.copyOfRange(words, from, from + size));
                Integer id = ids.get(part);
                if (id == null) id = ids.get(bare(part));
                if (id != null) return id;
            }
        return UNKNOWN;
    }

    private static String[] words(String text) { return text.split(" "); }

    private static String bare(String text) {
        int from = 0, to = text.length();
        while (from < to && !Character.isLetterOrDigit(text.charAt(from))) from++;
        while (to > from && !Character.isLetterOrDigit(text.charAt(to - 1))) to--;
        return text.substring(from, to);
    }

    static String clean(String shown) {
        StringBuilder out = new StringBuilder(shown.length());
        for (int i = 0; i < shown.length();) {
            int c = shown.codePointAt(i);
            i += Character.charCount(c);
            if (c == '§') i = Math.min(shown.length(), i + 1);
            else if (Character.isLetterOrDigit(c) && c != 'À' || punctuation(c)) out.appendCodePoint(c);
            else if (!out.isEmpty() && out.charAt(out.length() - 1) != ' ') out.append(' ');
        }
        return out.toString().strip();
    }

    private static boolean punctuation(int c) {
        return switch (Character.getType(c)) {
            case Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
                Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION, Character.OTHER_PUNCTUATION -> true;
            default -> false;
        };
    }
}
