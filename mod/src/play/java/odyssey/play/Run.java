package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import odyssey.Brand;
import odyssey.game.Apart;
import odyssey.game.GuardRun;
import odyssey.game.HallRun;
import odyssey.game.Health;
import odyssey.game.LocalChat;
import odyssey.game.ReleaseRun;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.platform.Client;
import odyssey.platform.Gpu;
import odyssey.settings.Setting;
import odyssey.settings.Settings;
import odyssey.ui.Ui;

@SuppressWarnings("UnstableApiUsage")
public final class Run extends Script implements FabricClientGameTest {
    public static final List<String> HEARD = new CopyOnWriteArrayList<>();
    private static final String STEPS = System.getProperty("play.steps", "tour");
    private long lost;

    public static final class ChatFault {
        public static volatile int lines, packets, reads;
        public static volatile boolean watching;
        private ChatFault() {}
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        game = context;
        input = context.getInput();
        context.runOnClient(mc -> {
            mc.options.guiScale().set(Integer.getInteger("play.scale", 4));
            mc.options.renderDistance().set(6);
        });
        String[] size = System.getProperty("play.size", "1920x1080").split("x");
        input.resizeWindow(Integer.parseInt(size[0]), Integer.parseInt(size[1]));
        if (STEPS.equals("guard")) {
            new GuardRun(game, this::shot).play();
            check("guard kept our look", () -> Health.reason().isEmpty());
            say("passed");
            return;
        }
        boolean mapped = STEPS.startsWith("map"), menu = STEPS.matches("homemenu|homeover"), wild = STEPS.startsWith("wild");
        if (mapped || menu || STEPS.contains("homepages")) odyssey.game.Painter.wanted = () -> true;
        if (STEPS.startsWith("mapland")) Settings.MAP_LAND.set(false);
        try (TestSingleplayerContext opened = context.worldBuilder().adjustSettings(state -> {
            if (wild) state.setSeed("mountains");
            state.setWorldType(state.getNormalPresetList().stream().filter(preset -> preset.preset().is(mapped || menu || wild ? WorldPresets.NORMAL : WorldPresets.FLAT)).findFirst().orElseThrow());
        }).create()) {
            world = opened;
            if (!mapped && !wild) scene();
            for (String step : STEPS.split(",")) {
                say("step " + step);
                play(step);
                if (!step.equals("fallback") && !modded("vulkanmod")) own(step);
            }
        }
        say("passed");
    }

    private void play(String step) {
        switch (step) {
            case "none" -> {}
            case "tour" -> tour();
            case "fallback" -> fallback();
            case "bridge" -> new ChatRun(this).bridge();
            case "bad" -> new ChatRun(this).badDays();
            case "chatload" -> new ChatRun(this).load();
            case "release" -> ReleaseRun.play(game, this::shot);
            case "hall" -> new HallRun(game, this::shot).play();
            case "together" -> new Together(this).play();
            case "pages" -> new Pages(this).look();
            case "home" -> new HomeRun(this).play();
            case "faces" -> new HomeRun(this).faces();
            case "outside" -> new HomeRun(this).outside();
            case "homepages" -> new HomeRun(this).everyPage();
            case "homemenu" -> {
                wynncraft();
                new HomeRun(this).menu();
                new MapRun(this, game, input, world).page();
            }
            case "homeover" -> {
                wynncraft();
                new HomeRun(this).over();
            }
            case "questsclip" -> new HomeRun(this).choosing("Quests", "Finish 8 world events", "Boat race", "Fight 100 wars together", "Earn 950M guild XP");
            case "levelclip" -> new HomeRun(this).choosing("Level", "Level 30", "Level 1", "Level 50", "Level 20");
            case "homeclip" -> new HomeRun(this).choosing("Home", "Fenn", "Back", "Ostrea", "Marrowhaven");
            case "hud" -> new HudRun(this).play();
            case "hudkeys" -> new HudRun(this).keys();
            case "hudrest" -> new HudRun(this).rest();
            case "hudclip" -> new HudRun(this).clip();
            case "sky" -> new SkyRun(this).stills();
            case "sky-real" -> new SkyRun(this).real();
            case "sky-none" -> new SkyRun(this).none();
            case "sky-first" -> new SkyRun(this).first();
            case "sky-level" -> new SkyRun(this).screen();
            case "sky-rules" -> new SkyRun(this).rules();
            case "sky-reload" -> new SkyRun(this).reload();
            case "sky-slow" -> new SkyRun(this).slow();
            case "sky-vulkanmod" -> new SkyRun(this).vulkanMod();
            case "wildlevels" -> new SkyRun(this).levels();
            case "rewards" -> new SkyRun(this).rewards();
            case "sidebar" -> new Beside(this).tour();
            case "sideuses" -> new Beside(this).uses();
            case "sidecreative" -> new Beside(this).creative();
            case "sideclip" -> new Beside(this).clip();
            case "map" -> new MapRun(this, game, input, world).tour();
            case "mapfirst" -> new MapRun(this, game, input, world).first();
            case "mapland" -> new MapRun(this, game, input, world).real();
            case "mapguard" -> new MapFinal(this, new MapRun(this, game, input, world), game, input, world).guard();
            case "mapscreens" -> new MapFinal(this, new MapRun(this, game, input, world), game, input, world).screens();
            case "mappaint" -> new MapFinal(this, new MapRun(this, game, input, world), game, input, world).paint();
            case "maptwo" -> new MapFinal(this, new MapRun(this, game, input, world), game, input, world).two();
            case "mapclip" -> new MapRun(this, game, input, world).clip();
            case "mapspeed" -> new MapRun(this, game, input, world).speed();
            default -> throw new IllegalArgumentException(step);
        }
    }

    private void scene() {
        command("gamerule advance_time false", "gamerule spawn_mobs false", "time set 6000", "gamemode creative @a");
        if (STEPS.matches("homemenu|homeover")) return;
        command("fill -24 -61 4 24 -61 40 minecraft:snow_block", "fill -24 -60 30 24 -52 34 minecraft:snow_block", "fill -14 -60 24 -6 -54 28 minecraft:quartz_block", "fill 6 -60 22 12 -56 26 minecraft:white_concrete",
            "fill -24 -61 -40 24 -50 -4 minecraft:blackstone hollow", "fill -12 -60 -24 12 -60 -20 minecraft:lava", "tp @a 0 -59 8 0 0");
        game.waitTicks(40);
    }

    private long told() {
        try (var lines = Files.lines(FabricLoader.getInstance().getGameDir().resolve("logs/latest.log"), StandardCharsets.ISO_8859_1)) {
            return lines.filter(line -> line.contains("Using the simple look")).count();
        } catch (IOException missing) {
            throw new AssertionError(missing);
        }
    }

    private void own(String step) {
        long times = told() - lost;
        check("our own look is still on after " + step + " and was never lost, " + times + " times", () -> Health.reason().isEmpty() && Gpu.missing() == null && times == 0);
    }

    private void flips(Setting<Boolean> setting, Runnable how) {
        for (int i = 0; i < 2; i++) {
            boolean before = setting.get();
            how.run();
            game.waitTicks(2);
            check(setting.label + " changed to " + !before, () -> setting.get() != before);
        }
    }

    private void tour() {
        open("settings");
        aim(200, 70);
        game.waitTicks(8);
        shot("settings");
        flips(Settings.ROLE_PING, () -> press(Settings.ROLE_PING.key));
        press("Play");
        point("Volume");
        input.holdMouse(LEFT);
        int[] to = game.computeOnClient(mc -> {
            Ui ui = ui();
            int[] at = ui.aim("Volume");
            return new int[] {at[0] - 29 * ui.dot(), at[1] + 14 * ui.dot()};
        });
        input.setCursorPos(to[0], to[1]);
        game.waitTicks(2);
        input.releaseMouse(LEFT);
        game.waitTicks(2);
        check("the slider followed the pointer to 10%", () -> Settings.PING_VOLUME.get() == 10);
        press("Sound");
        game.waitTicks(6);
        still("menu");
        press("Chime");
        check("the menu chose Chime", () -> Settings.PING_SOUND.get().equals("Chime"));
        press("Sound");
        click(20, 30);
        check("a click outside closed only the menu", () -> Client.shown() instanceof StageScreen);
        input.typeChars("so");
        game.waitTicks(8);
        control('a');
        control('c');
        String copied = clipboard();
        check("Ctrl+A and Ctrl+C copied the search", () -> copied.equals("so"));
        press(ESCAPE, 2);
        check("Esc cleared the search and stayed", () -> Client.shown() instanceof StageScreen);
        HEARD.clear();
        shut();
        open("settings");
        for (int i = 0; i < 20 && !game.computeOnClient(mc -> ui().spoken()[0].startsWith(Settings.ROLE_PING.label)); i++) press(InputConstants.KEY_TAB, 0);
        game.waitTicks(12);
        check("the narrator said the name and state", () -> HEARD.stream().anyMatch(text -> text.contains(Settings.ROLE_PING.label + ", on")));
        flips(Settings.ROLE_PING, () -> press(ENTER, 0));
        click(2, -20);
        game.waitTicks(4);
        check("a click outside closed the screen", () -> Client.shown() == null);
        slash(" set ping.volume 45");
        game.waitTicks(4);
        check("the command set the volume, and the file holds it", () -> Settings.PING_VOLUME.get() == 45 && saved(Path.of(Brand.ID + ".json"), "\"ping.volume\": \"45\""));
        type("");
        check("the command left no draft", () -> Client.shown() instanceof ChatScreen screen && LocalChat.draft(screen).isEmpty());
        shut();
    }

    private void simple(String why) { check("the simple look because of " + why, () -> Health.reason().contains(why)); }

    private void ours(String after) { check("our own look is back after " + after, () -> Health.reason().isEmpty() && Apart.drawn(2)); }

    private void refuse(String where, int times) {
        game.runOnClient(mc -> {
            Probe.refused = 0;
            Probe.refusals = times;
            Probe.refusing = where;
        });
    }

    private void quiet(String after) {
        game.waitTicks(20);
        int painted = game.computeOnClient(mc -> Probe.rebuilt);
        game.waitTicks(40);
        int more = game.computeOnClient(mc -> Probe.rebuilt) - painted;
        check("nothing keeps repainting after " + after + ", " + more + " times in 40 ticks", () -> more == 0);
    }

    private static int other(Path one, Path two) {
        var a = read(one);
        var b = read(two);
        int out = 0;
        for (int y = 0; y < 380; y++) for (int x = 0; x < a.getWidth(); x++) {
            int far = 0;
            for (int shift = 0; shift < 24; shift += 8) far = Math.max(far, Math.abs((a.getRGB(x, y) >> shift & 255) - (b.getRGB(x, y) >> shift & 255)));
            if (far > 24) out++;
        }
        return out;
    }

    private void fallback() {
        overhead();
        ours("the start");
        for (String kind : List.of("syntax", "empty")) {
            packs("file/broken-" + kind, true);
            open("settings");
            simple(kind.equals("syntax") ? "did not compile" : "drew no pixels");
            shot("fallback-" + kind);
            shut();
            packs("file/broken-" + kind, false);
            ours("the " + kind + " shader");
        }
        once();
        game.runOnClient(mc -> Probe.unhook());
        game.waitTicks(20);
        simple("draw call");
        game.runOnClient(mc -> Probe.hookless = false);
        mended("the missing draw call");
        Probe.unhooked = true;
        game.runOnClient(mc -> Health.recheck());
        open("find mythic bow");
        simple("draw list");
        shot("fallback-unhooked");
        shut();
        Probe.unhooked = false;
        mended("the missing draw list");
        refuse("painting", 1);
        game.waitTicks(20);
        check("the HUD stays away in this world, and our look stays on", () -> Probe.refused == 1 && !Apart.drawn(2) && Health.reason().isEmpty());
        command("execute in minecraft:the_end run tp @a 100 60 0");
        game.waitFor(mc -> mc.level != null && mc.level.dimension() == Level.END, 400);
        game.waitTicks(60);
        ours("the next world");
        for (String where : List.of("sending", "drawing")) {
            refuse(where, -1);
            long from = System.nanoTime();
            while (System.nanoTime() - from < 2_000_000_000L) game.waitTick();
            simple("refused");
            still("fallback-" + where);
            refuse("", 0);
            open("settings");
            shut();
            ours("a page was opened");
        }
        lost = told();
    }

    private void mended(String what) {
        game.waitTicks(4);
        game.runOnClient(mc -> Health.recheck());
        game.waitTicks(20);
        ours(what);
    }

    private void once() {
        for (String name : List.of("first-pieces", "first-sending", "sending", "drawing")) {
            boolean first = name.startsWith("first-");
            Path before = still("refused-" + name + "-before");
            refuse(name.substring(first ? 6 : 0), 1);
            if (first) game.runOnClient(mc -> Probe.empty(2));
            game.waitTicks(4);
            int left = other(before, still("refused-" + name + "-after"));
            check("one refusal of " + name + " keeps our look, and the next frame is complete, " + left + " other pixels", () -> Probe.refused == 1 && Health.reason().isEmpty() && left < 200);
            quiet(name + " was refused");
        }
    }
}
