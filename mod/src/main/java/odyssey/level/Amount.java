package odyssey.level;

import java.util.Locale;

public final class Amount {
    private static final String[] SIZES = {"", "K", "M", "B", "T"};

    private Amount() {}

    public static String text(long amount) {
        if (amount < 10_000) return String.format(Locale.ROOT, "%,d", amount);
        long unit = 1;
        int size = 0;
        while (amount / unit >= 1000 && size < SIZES.length - 1) {
            unit *= 1000;
            size++;
        }
        long tenths = amount / (unit / 10);
        return (tenths < 100 && tenths % 10 > 0 ? tenths / 10 + "." + tenths % 10 : String.format(Locale.ROOT, "%,d", tenths / 10)) + SIZES[size];
    }
}
