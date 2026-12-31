package odyssey.hud;

import java.util.ArrayList;
import java.util.List;

public record Other(String name, Box box) {
    private static final int SLACK = 2;

    public static List<Other> drawn(List<Other> all, List<int[]> seen, int scale) {
        List<Other> out = new ArrayList<>();
        for (Other one : all) {
            int left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = 0, bottom = 0, slack = SLACK * scale;
            Box box = one.box;
            for (int[] at : seen) {
                if (at[0] * scale < box.x() - slack || at[1] * scale < box.y() - slack || at[2] * scale > box.right() + slack || at[3] * scale > box.bottom() + slack) continue;
                left = Math.min(left, at[0]);
                top = Math.min(top, at[1]);
                right = Math.max(right, at[2]);
                bottom = Math.max(bottom, at[3]);
            }
            if (right <= left || bottom <= top) continue;
            Box real = new Box(left * scale, top * scale, (right - left) * scale, (bottom - top) * scale);
            if (out.stream().noneMatch(other -> other.box.equals(real))) out.add(new Other(one.name, real));
        }
        return out;
    }
}
