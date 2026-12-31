package odyssey.game;

import com.mojang.blaze3d.platform.InputConstants;
import java.net.NetworkInterface;
import java.nio.file.Files;
import java.util.function.Consumer;
import odyssey.Brand;
import odyssey.map.MapView;
import odyssey.map.Pins;
import odyssey.map.WorldMap;
import odyssey.platform.Client;
import odyssey.play.Run.ChatFault;
import odyssey.settings.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

@SuppressWarnings("UnstableApiUsage")
public final class GuardRun {
    public static volatile ServerData address;
    public static volatile int attempts, opens, closes, relays, copies, idleTicks, requests;
    private final ClientGameTestContext game;
    private final Consumer<String> shot;

    public GuardRun(ClientGameTestContext game, Consumer<String> shot) {
        this.game = game;
        this.shot = shot;
    }

    private static void require(boolean good, String reason) {
        if (!good) throw new AssertionError(reason);
    }

    public static void blockedLine(String label) {
        require(!Chat.reading(), "Reader active " + label);
        int before = ChatFault.reads, sent = relays;
        LocalChat.guild(Component.literal(" " + label));
        require(ChatFault.reads == before && relays == sent, "Guild packet reached bridge " + label);
        System.out.println("[play] no guild read or relay " + label);
    }

    public void play() {
        try {
            var interfaces = NetworkInterface.networkInterfaces().toList();
            require(interfaces.size() == 1 && interfaces.getFirst().isLoopback(), "Expected loopback alone");
        } catch (java.net.SocketException failure) { throw new AssertionError(failure); }
        require(Boolean.getBoolean("play.isolated"), "Use the isolated launcher");
        world("example.org", "other", "play.wynncraft.com");
        world("play.wynncraft.com.evil", "lookalike", "wynncraft.net");
        world("wynncraft.org", "parked", null);
        address = new ServerData("Home", "play.wynncraft.com", ServerData.Type.OTHER);
        try (var world = flat()) {
            world.getServer().runCommand("tp @a 0 -59 8 0 0");
            ownership(true);
        } finally { address = null; }
    }

    private TestSingleplayerContext flat() {
        return game.worldBuilder().adjustSettings(state -> state.setWorldType(state.getNormalPresetList().stream()
                .filter(preset -> preset.preset().is(WorldPresets.FLAT)).findFirst().orElseThrow())).create();
    }

    private void ownership(boolean allowed) {
        game.runOnClient(mc -> {
            Stage.main().open(new MapView());
            WorldMap.get().lands(true);
        });
        game.waitFor(mc -> WorldMap.get().settled() && (!allowed || requests > 0), 400);
        game.waitTicks(20);
        game.runOnClient(mc -> {
            require(Stage.main().open() && WorldMap.get().lands() && Painter.there() == allowed, "Wrong map or address");
            require(requests == (allowed ? 1 : 0), "Unexpected territory requests on " + address.ip + ": " + requests);
            System.out.printf("[play] %s with map open, territory requests %d%n", address.ip, requests);
        });
        shot.accept(allowed ? "guard-owners" : "guard-no-owners");
        game.getInput().pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(6);
    }

    private void world(String host, String label, String allowed) {
        int initial = idleTicks, started = opens, logins = attempts;
        address = new ServerData(label, host, ServerData.Type.OTHER);
        try (var world = flat()) {
            world.getServer().runCommand("tp @a 0 -59 8 0 0");
            game.runOnClient(mc -> Pins.add(new Pins.Pin("Old Mill", 90, 60, 208, Brand.ACCENT)));
            game.waitTicks(60);
            require(idleTicks > initial, "Map did not stay idle in " + label);
            if (host.equals("example.org")) ownership(false);
            outside(label, started, logins);
            if (allowed == null) return;
            int closed = closes;
            game.runOnClient(mc -> address = new ServerData("Home", allowed, ServerData.Type.OTHER));
            game.waitFor(mc -> Chat.connection() != null && attempts > logins, 40);
            require(opens == started + 1, "Expected exactly one bridge, opened " + (opens - started) + ", closed " + (closes - closed) + ", sign-ins " + (attempts - logins));
            hud(allowed, true);
            game.runOnClient(mc -> {
                require(Chat.connection() != null && !Chat.connection().connected(), "Expected an isolated bridge");
                address = new ServerData(label, host, ServerData.Type.OTHER);
            });
            game.waitFor(mc -> Chat.connection() == null && closes == closed + 1, 20);
            outside("left-" + label, started + 1, attempts);
        } finally { address = null; }
    }

    private void outside(String label, int started, int logins) {
        game.runOnClient(mc -> {
            require(Chat.connection() == null, "Bridge active " + label);
            blockedLine(label);
        });
        hud(label, false);
        require(opens == started && attempts == logins, "Sign-in started " + label);
        require(copies == 0 && !Files.exists(Mod.FOLDERS.painted()), "Map painted " + label);
    }

    private void hud(String label, boolean visible) {
        game.waitTicks(10);
        float before = game.computeOnClient(mc -> Stage.hud().ui().now());
        game.waitTicks(10);
        float after = game.computeOnClient(mc -> {
            require(mc.getCurrentServer() == address && Client.shown() == null && !Stage.hud().open(), "Wrong screen or address");
            require(Painter.wanted.getAsBoolean() == visible, "Unexpected map address decision " + label);
            require(!Overhead.everywhere && !Painter.rehearsal && !Sky.forced, "Guard disabled");
            require(Settings.BRIDGE.get() && Settings.HUD.get() && Settings.MAP.get() && Settings.MAP_PAINT.get(), "Feature off");
            return Stage.hud().ui().now();
        });
        System.out.printf("[play] %s HUD %.4f -> %.4f, bridges %d closed %d attempts %d reads %d relays %d idle map ticks %d copies %d%n",
            address.ip, before, after, opens, closes, attempts, ChatFault.reads, relays, idleTicks, copies);
        shot.accept("guard-" + label);
        require(visible ? after > before : after == before, "Unexpected HUD drawing " + label);
    }
}
