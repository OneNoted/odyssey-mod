package odyssey.sidebar;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record Amount(int count, String words, int end, int from) {
    private static final Pattern TIMES = Pattern.compile("\\s*([1-9]\\d{0,3})\\s*[xX×](?:\\s+(.*))?");

    public static Amount of(String text) {
        Matcher found = TIMES.matcher(text);
        if (!found.matches()) return null;
        boolean bare = found.group(2) == null;
        String before = bare ? text : text.substring(0, found.start(2));
        return new Amount(Integer.parseInt(found.group(1)), bare ? "" : found.group(2), before.stripTrailing().length(), before.length());
    }
}
