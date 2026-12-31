package odyssey.ui;

import java.util.ArrayList;
import java.util.List;

public final class Art {
    record Plane(char key, int top, int middle, int bottom) {}

    static final Art EDEL = new Art("....kk...|...kwmk..|..kwhmk..|..khhmdk.|.kkhhmdk.|kwmkhmdk.|khmkcmdk.|kcdkcddk.|.kkkkkk..");
    static final Art[] MARKS = {
        new Art(".........|.........|.........|....w....|...wbd...|..wbbad..|.wbabaad.|.........|........."),
        new Art(".........|.........|.....w...|....wbd..|..wwbbdd.|.wbbwbadd|wbabbaadd|.........|........."),
        new Art(".........|.........|...www...|..wbadd..|.wwbaddw.|wwbbadddw|wbbaaddda|.........|........."),
        new Art(".........|....w....|....wd...|...wbd...|..wbbdd..|..wbaddd.|wwbabaddd|.........|........."),
        new Art("....w....|....wd...|...wwd...|...wwdd..|..wwbdd..|..wwbddd.|.wwbadddd|wwbaaaddd|........."),
        new Art("....w....|...wwd...|...wbdd..|..wwbddw.|.wwbbadww|wwbwbaddd|wbbabaddd|.........|.........")};
    public static int edel(int key) {
        return switch (key) {
            case 'k' -> 0xFF2A1766;
            case 'd' -> 0xFF5A35C8;
            case 'm' -> 0xFF9270EE;
            case 'l' -> 0xFFC39BFF;
            case 'c' -> 0xFF8CCBEE;
            case 'h' -> 0xFFD5E2FA;
            case 'w' -> 0xFFF3F1FF;
            default -> 0;
        };
    }

    public static int edel(int x, int y) { return edel(EDEL.key(x, y)); }

    int key(int x, int y) {
        if (x < 0 || y < 0 || x >= 9 || y >= 9) return 0;
        for (Plane plane : planes) if (((y < 3 ? plane.top : y < 6 ? plane.middle : plane.bottom) >> y % 3 * 9 + x & 1) == 1) return plane.key;
        return 0;
    }

    final List<Plane> planes = new ArrayList<>();

    private Art(String dots) {
        String rows = dots.replace("|", "");
        rows.chars().filter(key -> key != '.').distinct().forEach(key -> planes.add(new Plane((char) key, word(rows, key, 0), word(rows, key, 27), word(rows, key, 54))));
    }

    private static int word(String rows, int key, int from) {
        int bits = 0;
        for (int i = 0; i < 27; i++) if (rows.charAt(from + i) == key) bits |= 1 << i;
        return bits;
    }
}
