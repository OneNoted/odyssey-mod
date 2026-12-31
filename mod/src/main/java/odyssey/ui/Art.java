package odyssey.ui;

import java.util.ArrayList;
import java.util.List;

public final class Art {
    record Plane(char key, int top, int middle, int bottom) {}

    static final Art SHARD = new Art("....1....|...113...|...123...|..11233..|..12233..|..22234..|...234...|...234...|....4....");
    static final Art[] MARKS = {
        new Art(".a..b..a.|.a..b..a.|..a.b.a..|..abbba..|...bwb...|..bwwwb..|..bwwwb..|...bwb...|........."),
        new Art(".........|...ddd...|..dbddd..|.ddbbdbd.|aadwbbdaa|.a.dbdd.a|..aaaaaa.|.........|........."),
        new Art("..bwwb...|.bwwwwb..|bwwbwwba.|wwwwwwba.|wwbwwbaa.|bwwwwbaa.|.bwbbaa..|..aaaa...|........."),
        new Art("...aba...|.abwwwba.|.bwkkkwb.|awkkkkkwa|bwkkkkkwb|awkkkkkwa|.bwkkkwb.|.abwwwba.|...aba..."),
        new Art("......ab.|......b..|.aa..b...|a..www..a|a..www..a|a..www..a|...b..aa.|..b......|.ba......"),
        new Art(".........|...bbb...|..bwwwb..|.bwkkkwb.|.bkkkkkb.|awwwwwwwa|aabbbbbaa|...bab...|.........")};
    static int shard(int key) {
        return switch (key) {
            case '1' -> 0xFFFFFFFF;
            case '2' -> 0xFFDCCBFF;
            case '3' -> 0xFFA585FF;
            case '4' -> 0xFF7A55F2;
            default -> 0;
        };
    }

    public static int shard(int x, int y) { return shard(SHARD.key(x, y)); }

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
