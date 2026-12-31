package odyssey.map;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import odyssey.settings.Shared;

public final class TwoGames {
    static final int SIDE = 34, LEFT = -120, TOP = -300;

    private TwoGames() {}

    static int[] palette() {
        int[] colors = new int[256];
        for (int i = 4; i < 256; i++) colors[i] = 0xFF000000 | i * 0x010305;
        return colors;
    }

    static Held.Seen chunk(int x, int z) {
        byte[] colors = new byte[256], depths = new byte[256];
        short[] tops = new short[256];
        Random dice = new Random(x * 31L + z);
        int lift = dice.nextInt(40), color = 1 + dice.nextInt(14);
        for (int i = 0; i < 256; i++) {
            colors[i] = (byte) (dice.nextInt(9) == 0 ? 12 : color);
            depths[i] = (byte) dice.nextInt(12);
            tops[i] = (short) (60 + lift + dice.nextInt(9));
        }
        return new Held.Seen(x, z, colors, tops, depths);
    }

    static List<int[]> area(int part, int parts, int row) {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < SIDE * SIDE; i++) if (i % parts == part) out.add(new int[] {LEFT + i % SIDE, TOP + row + i / SIDE});
        return out;
    }

    static List<int[]> wide() {
        List<int[]> out = new ArrayList<>();
        for (int z = -384; z < -330; z++) for (int x = -160; x < 128; x++) out.add(new int[] {x, z});
        return out;
    }

    public static void main(String[] args) throws Exception {
        Path folder = Path.of(args[1]);
        int part = Integer.parseInt(args[2]);
        switch (args[0]) {
            case "paint" -> {
                Painted land = open(folder);
                List<Held.Seen> all = wide().stream().filter(at -> (at[0] & 1) == part).map(at -> chunk(at[0], at[1])).toList();
                answer();
                all.forEach(land::paint);
            }
            case "paint-wait-paint" -> {
                Painted land = open(folder);
                for (int[] at : area(0, 1, 0)) land.paint(chunk(at[0], at[1]));
                answer();
                for (int[] at : area(0, 1, SIDE * 2)) land.paint(chunk(at[0], at[1]));
            }
            case "first" -> {
                answer();
                Painted land = open(folder);
                for (int i = 0; i < 20; i++) land.paint(chunk(LEFT + part * 8 + i % 5, TOP + i / 5));
            }
            case "hold" -> new Shared(folder.resolve("painted.lock")).alone(TwoGames::answer);
            case "forget" -> open(folder).forget();
            case "churn" -> {
                Painted land = open(folder);
                Random dice = new Random();
                System.out.println("ready");
                while (true) land.paint(chunk(LEFT + dice.nextInt(SIDE), TOP + dice.nextInt(SIDE)));
            }
            case "forget-often" -> {
                Painted land = open(folder);
                System.out.println("ready");
                while (true) land.forget();
            }
            case "pins" -> {
                Pins.start(folder.resolve("pins.json"), problem -> { throw new IllegalStateException(problem); });
                for (int i = 0; i < 40; i++) {
                    Pins.add(new Pins.Pin("pin " + part + " " + i, i, part, 0, -1));
                    if (i % 4 == 3) Pins.remove(new Pins.Pin("pin " + part + " " + (i - 1), i - 1, part, 0, -1));
                    Thread.sleep(2);
                }
                Worker.finish();
            }
            default -> throw new IllegalArgumentException(Arrays.toString(args));
        }
        System.out.println("done");
    }

    private static Painted open(Path folder) throws java.io.IOException { return new Painted(folder.resolve("painted.bin"), palette()); }

    private static void answer() throws java.io.IOException {
        System.out.println("ready");
        if (System.in.read() < 0) throw new IllegalStateException("The test went away");
    }
}
