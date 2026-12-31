package odyssey.play;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.zip.CRC32;
import odyssey.Brand;
import odyssey.game.Painter;
import odyssey.lookup.Positions;
import odyssey.map.Painted;
import odyssey.map.Pins;
import odyssey.map.Worker;
import odyssey.map.WorldMap;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

@SuppressWarnings("UnstableApiUsage")
final class MapFinal {
    private static final UUID WORLD = UUID.fromString("16ff7452-714f-2752-b3cd-c3cb2068f6af");
    private static final int LONG = 2400;
    private final Run run;
    private final MapRun map;
    private final ClientGameTestContext game;
    private final TestInput input;
    private final TestSingleplayerContext world;
    private final Path folder = FabricLoader.getInstance().getGameDir();

    MapFinal(Run run, MapRun map, ClientGameTestContext game, TestInput input, TestSingleplayerContext world) {
        this.run = run;
        this.map = map;
        this.game = game;
        this.input = input;
        this.world = world;
    }

    private Path land() { return folder.resolve("." + Brand.ID + "-map").resolve("painted.bin"); }

    static ClientboundPlayerInfoUpdatePacket named(String text) {
        var packet = new ClientboundPlayerInfoUpdatePacket(EnumSet.of(Action.ADD_PLAYER, Action.UPDATE_LISTED, Action.UPDATE_DISPLAY_NAME), List.<ServerPlayer>of());
        var entry = new ClientboundPlayerInfoUpdatePacket.Entry(WORLD, new GameProfile(WORLD, "world"), true, 0, GameType.SURVIVAL, Component.literal(text), false, 0, null);
        try {
            for (Field field : ClientboundPlayerInfoUpdatePacket.class.getDeclaredFields()) if (field.getType() == List.class) {
                field.setAccessible(true);
                field.set(packet, List.of(entry));
            }
        } catch (IllegalAccessException closed) {
            throw new IllegalStateException(closed);
        }
        if (packet.entries().size() != 1) throw new AssertionError("The player list entry is missing");
        return packet;
    }

    private void list(String text) {
        world.getServer().runOnServer(server -> {
            var packet = named(text);
            server.getPlayerList().broadcastAll(packet);
        });
        game.waitTicks(20);
    }

    private void go(int x, int y, int z) {
        world.getServer().runCommand("tp @a " + (x + .5) + " " + y + " " + (z + .5) + " 200 35");
        game.waitFor(mc -> Math.abs(mc.player.getX() - x - .5) < .1 && Math.abs(mc.player.getY() - y) < .1 && Math.abs(mc.player.getZ() - z - .5) < .1, 200);
        game.waitTick();
    }

    private void walk(int[] path) { for (int[] at : Trail.steps(path)) go(at[0], at[1], at[2]); }

    private int painted(int x, int z) {
        return game.computeOnClient(mc -> {
            Painted land = WorldMap.painted();
            int sum = 0;
            for (int dz = -4; dz <= 4; dz++) for (int dx = -4; dx <= 4; dx++) if (land.covers((x >> 4) + dx, (z >> 4) + dz)) sum++;
            return sum;
        });
    }

    private int everywhere() {
        return game.computeOnClient(mc -> {
            int sum = 0;
            for (int z = -384; z < 0; z++) for (int x = -160; x < 128; x++) if (WorldMap.painted().covers(x, z)) sum++;
            return sum;
        });
    }

    private void loaded(int x, int z) {
        game.waitFor(mc -> {
            for (int dz = -4; dz <= 4; dz++) for (int dx = -4; dx <= 4; dx++) if (!mc.level.getChunkSource().hasChunk((x >> 4) + dx, (z >> 4) + dz)) return false;
            return true;
        }, LONG);
        game.waitTicks(400);
    }

    private void full(int x, int z) {
        game.waitFor(mc -> {
            for (int dz = -4; dz <= 4; dz++) for (int dx = -4; dx <= 4; dx++) if (!WorldMap.painted().covers((x >> 4) + dx, (z >> 4) + dz)) return false;
            return true;
        }, LONG);
    }

    private long sum() {
        CRC32 sum = new CRC32();
        try (InputStream in = Files.newInputStream(land())) {
            byte[] part = new byte[1 << 20];
            for (int read = in.read(part); read >= 0; read = in.read(part)) sum.update(part, 0, read);
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
        return sum.getValue();
    }

    private void begin() {
        run.check("the guard is on", () -> !Painter.rehearsal);
        world.getServer().runCommand("gamemode spectator @a");
        world.getServer().runCommand("gamerule advance_time false");
        go(-256, 150, -3000);
    }

    void screens() {
        begin();
        game.waitTicks(200);
        run.check("a world the player list does not name leaves no mark", () -> !Files.exists(land()));
        whole();
        map.look();
        map.screens();
        keys();
    }

    void paint() {
        map.walk();
        map.land();
        kingdom();
    }

    void guard() {
        Trail trail;
        try {
            trail = Trail.choose(Positions.stored(folder.resolve("." + Brand.ID + "-cache").resolve("lookup.bin")));
        } catch (IOException missing) {
            throw new UncheckedIOException(missing);
        }
        int[] walk = trail.walk(), room = trail.room();
        Run.say("the walk is %s, the room is %s".formatted(java.util.Arrays.toString(walk), java.util.Arrays.toString(room)));
        begin();
        list("§f  §lGlobal [NA1]");
        run.check("the player list names the world", () -> WorldMap.player() != null);
        game.waitFor(mc -> Files.exists(folder.resolve("." + Brand.ID + "-cache").resolve("places.bin")), 400);
        game.waitTicks(120);
        walk(room);
        loaded(room[3], room[5]);
        int held = everywhere();
        Run.say("in the room, %d chunks were painted".formatted(held));
        run.check("a room with two known places is not painted", () -> held == 0);

        walk(walk);
        full(walk[6], walk[8]);
        run.check("land is painted after a walk past three known places", () -> true);
        int behind = painted(room[3], room[5]);
        run.check("the room stayed unpainted when the walk was trusted", () -> behind == 0);
        for (int last = -1; last != everywhere(); game.waitTicks(200)) last = everywhere();
        long before = sum();
        walk(room);
        loaded(room[3], room[5]);
        long after = sum();
        run.check("coming back to the room changes nothing in the file", () -> before == after);
        map.open();
        map.shot("map-room");
        map.shut();

        Painter.rehearsal = true;
        go(room[3] + 40, room[4], room[5]);
        full(room[3], room[5]);
        run.check("without the guard the same room is painted", () -> true);
        map.ours();
    }

    private void kingdom() {
        go(1520, 150, -1800);
        game.waitFor(mc -> WorldMap.painted().covers(95, -113) && WorldMap.painted().covers(94, -113), LONG);
        loaded(1520, -1800);
        int inside = game.computeOnClient(mc -> {
            int sum = 0;
            for (int z = -128; z < -96; z++) for (int x = 96; x < 128; x++) if (WorldMap.painted().covers(x, z)) sum++;
            return sum;
        });
        run.check("the listed room stays unpainted even without the guard", () -> inside == 0);
        map.ours();
    }


    private double[] view() { return game.computeOnClient(mc -> new double[] {WorldMap.get().view.x(), WorldMap.get().view.z(), WorldMap.get().view.far()}); }

    private static boolean same(double[] a, double[] b) { return Math.abs(a[0] - b[0]) < 2 && Math.abs(a[1] - b[1]) < 2 && Math.abs(a[2] - b[2]) < .01; }

    private void whole() {
        run.check("we don't know where the player is", () -> WorldMap.player() == null);
        map.open();
        double[] first = view();
        map.shot("map-whole-world");
        input.pressKey(InputConstants.KEY_PAGEUP);
        game.waitTicks(40);
        double[] closer = view();
        input.pressKey(InputConstants.KEY_HOME);
        game.waitTicks(60);
        double[] all = view();
        run.check("the map opened on the whole world", () -> same(first, all) && closer[2] > all[2]);
        map.shut();
    }

    private double[] found(String text, int down, int up) {
        map.open();
        input.typeChars(text);
        game.waitTicks(6);
        for (int i = 0; i < down; i++) input.pressKey(InputConstants.KEY_DOWN);
        for (int i = 0; i < up; i++) input.pressKey(InputConstants.KEY_UP);
        game.waitTicks(4);
        if (down > 0 && up == 0) map.shot("map-keys-" + down);
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(80);
        run.check("Enter chose a place", () -> WorldMap.get().chosen() != null);
        double[] at = view();
        map.shut();
        return at;
    }

    private void keys() {
        double[] first = found("mine", 0, 0), second = found("mine", 1, 0), third = found("mine", 2, 0), back = found("mine", 2, 1);
        run.check("Down and Up choose another search result", () -> !same(first, second) && !same(second, third) && same(second, back));
    }

    private static void write(Path file) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, "");
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }

    void two() {
        Path meet = Path.of(System.getProperty("play.meet"));
        String me = System.getProperty("play.me"), other = me.equals("a") ? "b" : "a";
        int[] mine = me.equals("a") ? new int[] {-1800, -3000} : new int[] {900, -900}, theirs = me.equals("a") ? new int[] {900, -900} : new int[] {-1800, -3000};
        Painter.rehearsal = true;
        world.getServer().runCommand("gamemode spectator @a");
        go(mine[0], 150, mine[1]);
        full(mine[0], mine[1]);
        map.open();
        write(meet.resolve("ready-" + me));
        game.waitFor(mc -> Files.exists(meet.resolve("ready-" + other)), 20 * 600);
        full(theirs[0], theirs[1]);
        run.check("this game sees the land the other one painted", () -> true);
        map.shot("map-two-" + me);
        game.runOnClient(mc -> Pins.add(new Pins.Pin("from " + me, mine[0], 0, mine[1], 0xFFFFFFFF)));
        game.waitFor(mc -> Pins.all().size() == 2, 400);
        run.check("both games have both pins", () -> Pins.all().stream().map(Pins.Pin::name).sorted().toList().equals(List.of("from a", "from b")));
        write(meet.resolve("pins-" + me));
        game.waitFor(mc -> Files.exists(meet.resolve("pins-" + other)), 1200);
        if (me.equals("a")) game.runOnClient(mc -> Worker.run(() -> WorldMap.painted().forget()));
        game.waitFor(mc -> !WorldMap.painted().covers(mine[0] >> 4, mine[1] >> 4) && !WorldMap.painted().covers(theirs[0] >> 4, theirs[1] >> 4), 400);
        run.check("what game a forgot is gone here too", () -> true);
        write(meet.resolve("done-" + me));
        game.waitFor(mc -> Files.exists(meet.resolve("done-" + other)), 1200);
        map.shut();
    }
}
