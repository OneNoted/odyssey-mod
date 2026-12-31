package odyssey.hud;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record Layout(Map<Integer, Place> places) {
    private static final Pattern SHARED = Pattern.compile("hud1:([A-Za-z0-9_-]+)");

    public Layout { places = Map.copyOf(places); }

    Place get(int code) { return places.get(code); }

    Layout with(int code, Place place) {
        Map<Integer, Place> next = new TreeMap<>(places);
        next.put(code, place);
        return new Layout(next);
    }

    public String text() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new TreeMap<>(places).forEach((code, place) -> {
            out.write(code);
            out.write(place.across() * 3 + place.down() | (place.shown() ? 16 : 0));
            number(out, place.x());
            number(out, place.y());
            out.write(place.percent());
        });
        out.write(sum(out.toByteArray(), out.size()));
        return "hud1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    static Layout read(String text, Layout base) {
        Matcher found = SHARED.matcher(text);
        if (!found.find()) return null;
        try {
            byte[] raw = Base64.getUrlDecoder().decode(found.group(1));
            int end = raw.length - 1;
            if (end < 5 || raw[end] != (byte) sum(raw, end)) return null;
            Map<Integer, Place> places = new TreeMap<>(base.places);
            int[] at = {0};
            while (at[0] < end) {
                int code = raw[at[0]++], way = raw[at[0]++], x = number(raw, at), y = number(raw, at);
                Place place = new Place((way & 15) / 3, (way & 15) % 3, x, y, raw[at[0]++] & 255, (way & 16) != 0);
                if (places.containsKey(code)) places.put(code, place);
            }
            return at[0] == end ? new Layout(places) : null;
        } catch (IllegalArgumentException | IndexOutOfBoundsException broken) {
            return null;
        }
    }

    private static int sum(byte[] raw, int end) {
        int sum = 7;
        for (int i = 0; i < end; i++) sum = sum * 31 + raw[i];
        return sum & 255;
    }

    private static void number(ByteArrayOutputStream out, int value) {
        int left = value << 1 ^ value >> 31;
        for (; left > 127; left >>>= 7) out.write(left & 127 | 128);
        out.write(left);
    }

    private static int number(byte[] raw, int[] at) {
        int value = 0;
        for (int shift = 0; shift < 21; shift += 7) {
            int part = raw[at[0]++];
            value |= (part & 127) << shift;
            if (part >= 0) break;
        }
        return value >>> 1 ^ -(value & 1);
    }
}
