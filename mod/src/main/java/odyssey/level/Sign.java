package odyssey.level;

import odyssey.ui.Art;
import odyssey.ui.Hue;
import odyssey.ui.Icon;
import odyssey.ui.Theme;
import odyssey.ui.Thing;

public enum Sign {
    SHARD(Hue.MAIN, null),
    EVENT(Thing.GUILD.mark.hue, null),
    GIFT(Icon.GIFT.hue, "..##.##..|...###...|#########|#+++#+++#|#########|.#++#++#.|.#++#++#.|.#++#++#.|.#######."),
    TICK(Icon.TICK.hue, ".........|.........|.......#.|......#..|.#...#...|..#.#....|...#.....|.........|........."),
    STAR(Hue.BLUE, "....#....|....#....|...#+#...|.##+++##.|#+++++++#|.##+++##.|...#+#...|....#....|....#....");

    static final int WIDE = 15;
    public final int color;
    private final String[] rows;

    Sign(Hue hue, String dots) {
        color = hue == Hue.MAIN ? Theme.WHITE : Theme.readable(hue.color, Tint.LOWER);
        rows = dots == null ? null : dots.split("\\|");
    }

    void paint(Dots out, int x, int y) {
        if (this == SHARD) out.art(x + 1, y, 9, 9, 1, Art::edel);
        else if (this == EVENT) thing(out, Thing.GUILD, x + WIDE / 2, y + 5, 1);
        else out.art(x + 3, y, 9, 9, 1, (dx, dy) -> switch (rows[dy].charAt(dx)) {
            case '#' -> color;
            case '+' -> odyssey.ui.Color.mix(Tint.LOWER, color, .45);
            default -> 0;
        });
    }

    static void thing(Dots out, Thing thing, int x, int y, int scale) { out.art(x - thing.wide * scale / 2, y - thing.tall * scale / 2, thing.wide, thing.tall, scale, thing::calm); }
}
