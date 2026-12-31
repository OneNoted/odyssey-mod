package odyssey.ui;

public final class Color {
    private Color() {}

    public static int alpha(int color, double alpha) { return (int) Math.round((color >>> 24) * alpha) << 24 | color & 0xFFFFFF; }

    public static int mix(int from, int to, double k) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = from >>> shift & 255, b = to >>> shift & 255;
            out |= (int) Math.round(a + (b - a) * k) << shift;
        }
        return out;
    }

    static double[] lch(int rgb) {
        double r = linear(rgb >> 16 & 255), g = linear(rgb >> 8 & 255), b = linear(rgb & 255);
        double l = Math.cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b), m = Math.cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b);
        double s = Math.cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b);
        double x = 1.9779984951 * l - 2.428592205 * m + .4505937099 * s, y = .0259040371 * l + .7827717662 * m - .808675766 * s;
        return new double[] {.2104542553 * l + .793617785 * m - .0040720468 * s, Math.hypot(x, y), Math.atan2(y, x)};
    }

    static int rgb(double light, double chroma, double hue) {
        double x = chroma * Math.cos(hue), y = chroma * Math.sin(hue);
        double l = Math.pow(light + .3963377774 * x + .2158037573 * y, 3), m = Math.pow(light - .1055613458 * x - .0638541728 * y, 3);
        double s = Math.pow(light - .0894841775 * x - 1.291485548 * y, 3);
        return 0xFF000000 | gamma(4.0767416621 * l - 3.3077115913 * m + .2309699292 * s) << 16
            | gamma(-1.2684380046 * l + 2.6097574011 * m - .3413193965 * s) << 8 | gamma(-.0041960863 * l - .7034186147 * m + 1.707614701 * s);
    }

    public static int lift(int rgb, int background, double ratio) {
        double needed = (light(background) + .05) * ratio - .05;
        if (light(rgb) >= needed) return rgb;
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        int low = Math.min(r, Math.min(g, b)), high = Math.max(r, Math.max(g, b));
        int start = low + high - 1, end = 510, out = 0xffffff;
        while (end - start > 1) {
            int middle = (start + end) / 2;
            int floor = high == low ? middle / 2 : Math.max(0, middle - 255);
            double scale = high == low ? 0 : (double) Math.min(middle, 510 - middle) / (high - low);
            int candidate = (floor + (int) Math.round((r - low) * scale)) << 16
                | (floor + (int) Math.round((g - low) * scale)) << 8 | (floor + (int) Math.round((b - low) * scale));
            if (light(candidate) < needed) start = middle;
            else { end = middle; out = candidate; }
        }
        return out;
    }

    static double contrast(int a, int b) {
        double x = light(a), y = light(b);
        return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
    }

    private static double light(int c) { return .2126 * linear(c >> 16 & 255) + .7152 * linear(c >> 8 & 255) + .0722 * linear(c & 255); }

    private static double linear(int c) { return c <= 10 ? c / 3294.6 : Math.pow((c / 255.0 + .055) / 1.055, 2.4); }

    private static int gamma(double c) {
        return (int) Math.round(255 * Math.clamp(c <= .0031308 ? 12.92 * c : 1.055 * Math.pow(c, 1 / 2.4) - .055, 0, 1));
    }
}
