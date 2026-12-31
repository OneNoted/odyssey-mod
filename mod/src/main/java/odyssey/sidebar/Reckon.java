package odyssey.sidebar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public record Reckon(String copy, List<String> lines) {
    private static final Pattern RANGE = Pattern.compile("\\s*\\d+-\\d+\\s*"), OPEN = Pattern.compile("[-+*/x(\\s]+$"),
        BEGUN = Pattern.compile("(?i)\\s*(\\d[\\d.,]*\\s*(stx|le|eb|em?)\\s*)*\\d[\\d.,]*\\s*(st?|l)|\\s*(\\d[\\d.,]*\\s*(stx|le|eb|em?)\\s*)+\\d[\\d.,]*\\s*"), THOUSANDS = Pattern.compile("(?<![\\d.,])[1-9]\\d{0,2}(,\\d{3})+(?![\\d,])");
    private static final String[] UNITS = {"stx", "le", "eb", "em", "e", "k", "m"};
    private static final double[] WORTH = {262144, 4096, 64, 1, 1, 1000, 1000000};
    private static final double MOST = 1e15;

    public static Reckon of(String text) {
        if (RANGE.matcher(text).matches()) return null;
        String plain = text.toLowerCase(Locale.ROOT).replace("×", "*").replace("÷", "/");
        plain = THOUSANDS.matcher(plain).replaceAll(number -> number.group().replace(",", "")).replace(',', '.');
        Reckon whole = read(plain);
        return whole == null ? read(OPEN.matcher(plain).replaceFirst("")) : whole;
    }

    public static boolean begun(String text) { return BEGUN.matcher(text).matches(); }

    private static Reckon read(String text) {
        Reader reader = new Reader(text);
        double value = reader.sum();
        reader.skip();
        if (reader.wrong || reader.at < text.length() || !reader.money && reader.steps == 0 || !(Math.abs(value) < MOST)) return null;
        return reader.money ? money(Math.round(value), text) : sum(value);
    }

    private static Reckon sum(double value) {
        String shown = number(value);
        long whole = (long) value;
        if (whole != value || whole <= 64) return new Reckon(shown.replace(",", ""), List.of(shown));
        return new Reckon(shown.replace(",", ""), List.of(shown, number(whole / 64) + (whole / 64 == 1 ? " stack" : " stacks") + (whole % 64 == 0 ? "" : " and " + whole % 64)));
    }

    private static Reckon money(long value, String typed) {
        String purse = purse(value, 0, "");
        List<String> lines = new ArrayList<>();
        if (Math.abs(value) >= WORTH[0]) lines.add(purse);
        lines.add(number(value) + (Math.abs(value) == 1 ? " emerald" : " emeralds"));
        if (Math.abs(value) >= WORTH[2]) lines.add(purse(value, 2, " "));
        if (Math.abs(value) >= WORTH[1]) lines.add(purse(value, 1, " "));
        String said = typed.replace(" ", "").replace("em", "e");
        lines.removeIf(line -> line.replaceAll("[ ,]|merald(s)?", "").equals(said));
        return lines.isEmpty() ? null : new Reckon(lines.getFirst().contains("emerald") ? Long.toString(value) : purse, List.copyOf(lines));
    }

    private static String purse(long value, int largest, String gap) {
        StringBuilder out = new StringBuilder();
        long left = Math.abs(value);
        for (int i = largest; i < 4; i++) {
            long some = left / (long) WORTH[i];
            left %= (long) WORTH[i];
            if (some > 0) out.append(out.isEmpty() ? value < 0 ? "-" : "" : " ").append(gap.isEmpty() ? Long.toString(some) : number(some)).append(gap).append(i == 3 ? "e" : UNITS[i]);
        }
        return out.toString();
    }

    private static String number(double value) {
        String out = String.format(Locale.ROOT, "%,.4f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
        return out.equals("-0") ? "0" : out;
    }

    private static final class Reader {
        private final String text;
        private int at, steps, depth;
        private boolean wrong, money, coin;

        private Reader(String text) { this.text = text; }

        private void skip() { while (at < text.length() && text.charAt(at) == ' ') at++; }

        private char next() {
            skip();
            return at < text.length() ? text.charAt(at) : 0;
        }

        private double sum() {
            double out = product();
            while (!wrong) {
                char sign = next();
                if (sign != '+' && sign != '-') break;
                at++;
                steps++;
                double more = product();
                out += sign == '-' ? -more : more;
            }
            return out;
        }

        private double product() {
            double out = part();
            while (!wrong) {
                char sign = next();
                if (sign != '*' && sign != 'x' && sign != '/') break;
                at++;
                steps++;
                double by = part();
                out = sign == '/' ? out / by : out * by;
            }
            return out;
        }

        private double part() {
            char first = next();
            if (++depth > 40) wrong = true;
            if (wrong) return 0;
            if (first == '-') {
                at++;
                return -part();
            }
            if (first == '(') {
                at++;
                double out = sum();
                wrong |= next() != ')' && at < text.length();
                at++;
                return out;
            }
            double out = amount();
            while (coin && !wrong && Character.isDigit(next())) {
                out += amount();
                wrong |= !coin;
            }
            return out;
        }

        private boolean ends(int after) {
            if (after == text.length() || !Character.isLetter(text.charAt(after))) return true;
            if (text.charAt(after++) != 'x') return false;
            while (after < text.length() && text.charAt(after) == ' ') after++;
            return after < text.length() && (Character.isDigit(text.charAt(after)) || text.charAt(after) == '(');
        }

        private double amount() {
            coin = false;
            int from = at;
            while (at < text.length() && (Character.isDigit(text.charAt(at)) || text.charAt(at) == '.')) at++;
            double out;
            try {
                out = Double.parseDouble(text.substring(from, at));
            } catch (NumberFormatException word) {
                wrong = true;
                return 0;
            }
            int unit = at;
            skip();
            for (int i = 0; i < UNITS.length; i++) if (text.startsWith(UNITS[i], at) && ends(at + UNITS[i].length())) {
                at += UNITS[i].length();
                coin = i < 5;
                money |= coin;
                return out * WORTH[i];
            }
            at = unit;
            return out;
        }
    }
}
