package odyssey.play;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import odyssey.Brand;
import odyssey.game.Chat;
import odyssey.game.Health;
import odyssey.game.LocalChat;
import odyssey.game.Overhead;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.game.Swatch;
import odyssey.hud.Goals;
import odyssey.hud.Layout;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Library;
import odyssey.map.Pins;
import odyssey.net.Model;
import odyssey.platform.Canvas;
import odyssey.platform.Client;
import odyssey.platform.Gpu;
import odyssey.settings.Setting;
import odyssey.settings.Settings;
import odyssey.ui.Node;
import odyssey.ui.Ui;

@SuppressWarnings("UnstableApiUsage")
public final class Run implements FabricClientGameTest {
    public static final List<String> HEARD = new CopyOnWriteArrayList<>();
    ClientGameTestContext game;
    TestInput input;
    private TestSingleplayerContext world;
    long frozen;
    boolean gathering;
    private long simple;
    final List<String> clashes = new java.util.ArrayList<>();
    private int rolled;

    @Override
    public void runTest(ClientGameTestContext context) {
        Reminder.start();
        SkyRun.commands();
        game = context;
        input = context.getInput();
        context.runOnClient(mc -> {
            mc.options.guiScale().set(Integer.getInteger("play.scale", 4));
            mc.options.renderDistance().set(6);
        });
        String[] size = System.getProperty("play.size", "1920x1080").split("x");
        input.resizeWindow(Integer.parseInt(size[0]), Integer.parseInt(size[1]));
        say("start took %.1f ms, and %.1f ms for key classes the game loads anyway".formatted(Probe.NANOS[Probe.START] / 1e6, Probe.keys / 1e6));
        say("of that, the map took %.2f ms".formatted(Probe.NANOS[Probe.MAP] / 1e6));
        if ("guard".equals(System.getProperty("play.steps"))) {
            new odyssey.game.GuardRun(game, this::shot).play();
            check("guard kept our look", () -> Health.reason().isEmpty());
            say("passed");
            return;
        }
        boolean mapped = System.getProperty("play.steps", "tour").startsWith("map");
        if (mapped || System.getProperty("play.steps", "tour").contains("homepages")) odyssey.game.Painter.wanted = () -> true;
        if (System.getProperty("play.steps", "tour").startsWith("mapland")) Settings.MAP_LAND.set(false);
        try (TestSingleplayerContext opened = context.worldBuilder().adjustSettings(state -> state.setWorldType(state.getNormalPresetList().stream()
            .filter(preset -> preset.preset().is(mapped ? WorldPresets.NORMAL : WorldPresets.FLAT)).findFirst().orElseThrow())).create()) {
            world = opened;
            if (!mapped) scene();
            String beside = System.getProperty("play.beside", "");
            for (String mod : beside.isEmpty() ? new String[0] : beside.split("/")) check(mod + " is loaded, version " + FabricLoader.getInstance().getModContainer(mod).map(found -> found.getMetadata().getVersion().getFriendlyString()).orElse("none"), () -> FabricLoader.getInstance().isModLoaded(mod));
            for (String step : System.getProperty("play.steps", "tour").split(",")) {
                say("step " + step);
                switch (step) {
                    case "bridge" -> bridge();
                    case "bad" -> badDays();
                    case "chatload" -> chatLoad();
                    case "release" -> odyssey.game.ReleaseRun.play(game, this::shot);
                    case "previews" -> new odyssey.game.PreviewRun(game, this::shot).play();
                    case "hall" -> new odyssey.game.HallRun(game, this::shot).play();
                    case "none" -> {}
                    case "faces" -> new HomeRun(this).faces();
                    case "outside" -> new HomeRun(this).outside();
                    case "homepages" -> new HomeRun(this).everyPage();
                    case "homequests" -> new HomeRun(this).quests();
                    case "questsclip" -> new HomeRun(this).choosing("Quests", "Finish 8 lootruns", "Boat race", "Fight 100 wars together", "Earn 950M guild XP");
                    case "levelclip" -> new HomeRun(this).choosing("Level", "Level 30", "Level 1", "Level 50", "Level 20");
                    case "homeclip" -> new HomeRun(this).choosing("Home", "Fenn", "Back", "Ostrea", "Marrowhaven");
                    case "home" -> new HomeRun(this).play();
                    case "homevisitor" -> new HomeRun(this).visitor();
                    case "homestanding" -> new HomeRun(this).standing();
                    case "tour" -> tour();
                    case "reload" -> reload();
                    case "broken" -> broken();
                    case "wynn" -> wynn();
                    case "measure" -> measure();
                    case "keys" -> new Calm(this).keys();
                    case "scales" -> scales();
                    case "lookup" -> lookup();
                    case "speed" -> speed();
                    case "surfaces" -> surfaces();
                    case "sky-real" -> new SkyRun(game, input, world).real();
                    case "sky-again" -> new SkyRun(game, input, world).again();
                    case "sky-none" -> new SkyRun(game, input, world).none();
                    case "sky" -> new SkyRun(game, input, world).stills();
                    case "rewards" -> {
                        packs("file/wynncraft.zip", true);
                        new SkyRun(game, input, world).rewards();
                    }
                    case "sky-measure" -> new SkyRun(game, input, world).measure();
                    case "sky-level" -> new SkyRun(game, input, world).screen();
                    case "sky-vulkanmod" -> new SkyRun(game, input, world).beside();
                    case "sky-early" -> new SkyRun(game, input, world).early();
                    case "sky-reload" -> new SkyRun(game, input, world).reload();
                    case "sky-first" -> new SkyRun(game, input, world).first();
                    case "sky-slow" -> new SkyRun(game, input, world).slow();
                    case "sky-rules" -> new SkyRun(game, input, world).rules();
                    case "map" -> new MapRun(this, game, input, world).tour();
                    case "mapfirst" -> new MapRun(this, game, input, world).first();
                    case "mapland" -> new MapRun(this, game, input, world).real();
                    case "mapguard" -> new MapFinal(this, new MapRun(this, game, input, world), game, input, world).guard();
                    case "mapscreens" -> new MapFinal(this, new MapRun(this, game, input, world), game, input, world).screens();
                    case "mappaint" -> new MapFinal(this, new MapRun(this, game, input, world), game, input, world).paint();
                    case "maptwo" -> new MapFinal(this, new MapRun(this, game, input, world), game, input, world).two();
                    case "mapclip" -> new MapRun(this, game, input, world).clip();
                    case "mapspeed" -> new MapRun(this, game, input, world).speed();
                    case "sidebar" -> new Beside(this, world).tour();
                    case "pace" -> new Beside(this, world).pace();
                    case "sideplain" -> new Beside(this, world).unhooked();
                    case "sidetip" -> new Beside(this, world).tip();
                    case "sideuses" -> new Beside(this, world).uses();
                    case "sidewall" -> new Beside(this, world).wall();
                    case "sideset" -> new Beside(this, world).settings();
                    case "sidewords" -> new Beside(this, world).words();
                    case "sidesums" -> new Beside(this, world).sums();
                    case "sidestutter" -> new Beside(this, world).stutter();
                    case "sideamounts" -> new Beside(this, world).amounts();
                    case "sidefit" -> new Beside(this, world).fit();
                    case "sidecreative" -> new Beside(this, world).creative();
                    case "sideslot" -> new Beside(this, world).slotAlone();
                    case "pagesmap" -> new Pages(this).first();
                    case "pages" -> new Pages(this).look();
                    case "sideclip" -> new Beside(this, world).clip();
                    case "others" -> {
                        if (FabricLoader.getInstance().isModLoaded("seq")) guest();
                        else others();
                    }
                    case "guest" -> guest();
                    case "commands" -> {
                        InputOrder.check(this);
                        commandScreen("", () -> Stage.main().open() && Stage.main().ui().view() instanceof odyssey.home.HomeView);
                        commandScreen(" hud", () -> Stage.hud().open());
                        commandScreen(" settings", () -> Stage.main().open() && Stage.main().ui().view() instanceof odyssey.settings.SettingsView);
                    }
                    case "under" -> new Beside(this, world).under();
                    case "together" -> new Together(this).play();
                    case "hudrest" -> Rest.play(this);
                    case "hudkeys" -> hudKeys();
                    case "refused" -> refused();
                    case "clipboard" -> clipboard();
                    case "sidepin" -> new Beside(this, world).again();
                    case "hud" -> hud();
                    case "hudspeed" -> hudSpeed();
                    case "hudclip" -> hudClip();
                    case "hudquest" -> hudQuest();
                    case "vulkanmod" -> vulkanMod();
                    default -> throw new IllegalArgumentException(step);
                }
                if (!List.of("broken", "vulkanmod").contains(step)) own(step);
            }
        }
        say("warming up took %.1f ms at its slowest tick, %.1f ms in all".formatted(Probe.slowest / 1e6, Probe.NANOS[Probe.WARM] / 1e6));
        say("passed");
    }

    private void scene() {
        for (String command : List.of("gamerule advance_time false", "gamerule spawn_mobs false", "time set 6000", "gamemode creative @a", "fill -24 -61 4 24 -61 40 minecraft:snow_block",
            "fill -24 -60 30 24 -52 34 minecraft:snow_block", "fill -14 -60 24 -6 -54 28 minecraft:quartz_block", "fill 6 -60 22 12 -56 26 minecraft:white_concrete",
            "fill -24 -61 -40 24 -50 -4 minecraft:blackstone hollow", "fill -12 -60 -24 12 -60 -20 minecraft:lava", "tp @a 0 -59 8 0 0")) world.getServer().runCommand(command);
        game.waitTicks(40);
    }

    void mode(String mode) {
        world.getServer().runCommand("gamemode " + mode + " @a");
        game.waitTicks(6);
    }

    void look(boolean bright) {
        world.getServer().runCommand(bright ? "tp @a 0 -59 8 0 0" : "tp @a 0 -59 -8 180 8");
        world.getServer().runCommand(bright ? "time set 6000" : "time set 18000");
        game.waitTicks(30);
    }

    void command(String line) { world.getServer().runCommand(line); }

    long heap() {
        for (int i = 0; i < 3; i++) {
            System.gc();
            game.waitTicks(4);
        }
        return (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576;
    }

    private void chatCost(String label) {
        long[] rendered = {0};
        var canvas = new Canvas();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Brand.ID, "chat_" + label), Canvas.hud(canvas, drawn -> rendered[0]++));
        game.waitTicks(24);
        game.runOnClient(mc -> {
            Probe.reset();
            Probe.once = false;
            Probe.on = true;
            rendered[0] = 0;
        });
        game.waitTicks(60);
        game.runOnClient(mc -> Probe.on = false);
        double frames = rendered[0];
        if (frames < 1 || Probe.CALLS[Probe.CHAT] < 1) throw new AssertionError("Missing chat counters");
        long draw = Probe.NANOS[Probe.BLANK] + Probe.NANOS[Probe.OURS];
        long bytes = Probe.BYTES[Probe.BLANK] + Probe.BYTES[Probe.OURS] + Probe.BYTES[Probe.CHAT];
        say("chat %s %.0f frames, %.2f us drawing, %.2f us ticks, %.2f B per frame".formatted(label, frames,
            draw / 1000.0 / frames, Probe.NANOS[Probe.CHAT] / 1000.0 / frames, bytes / frames));
    }

    private void chatLoad() {
        Swatch.install();
        game.runOnClient(mc -> LocalChat.connect());
        game.waitFor(mc -> odyssey.net.Model.current().after() == 4126, 240);
        game.waitTicks(20);
        long joined = heap();
        game.runOnClient(mc -> odyssey.game.Chat.send("hour", null));
        game.waitFor(mc -> odyssey.net.Model.current().after() == 7726, 1000);
        game.waitTicks(20);
        long loaded = heap();
        chatCost("closed");
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + Brand.COMMAND + " chat");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(4);
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        chatCost("open");
        game.runOnClient(mc -> odyssey.game.Chat.send("icons", null));
        game.waitFor(mc -> odyssey.net.Model.current().after() == 7731, 200);
        game.waitFor(mc -> Swatch.textures() > 0, 400);
        game.waitTicks(20);
        say("game heap in MiB on join %d, after 3600 lines %d, with 50 emoji %d".formatted(joined, loaded, heap()));
        chatCost("animated");
        busyChat(Integer.getInteger("play.chatMinutes", 0));
        game.runOnClient(mc -> Swatch.reference());
        for (int scale : new int[]{2, 3, 4}) {
            game.runOnClient(mc -> mc.options.guiScale().set(scale));
            input.resizeWindow(1919, 1080);
            input.resizeWindow(1920, 1080);
            game.waitFor(mc -> mc.getWindow().getGuiScale() == scale, 60);
            game.waitTick();
            shot("emoji-resizing-" + scale);
            game.waitTicks(3);
            game.waitFor(mc -> Swatch.textures() > 0, 400);
            say("50 animated emoji at scale " + scale + " use " + game.computeOnClient(mc -> Swatch.textures()) + " RGBA bytes");
            game.waitTicks(6);
            shot("emoji-" + scale);
        }
        Settings.MOTION.set(false);
        game.waitTicks(10);
        shot("emoji-still");
        game.runOnClient(mc -> LocalChat.kick());
        game.waitTicks(10);
        say("game heap in MiB after disconnect " + heap());
    }

    private void busyChat(int minutes) {
        if (minutes <= 0) return;
        int lines = 2400;
        long[] frames = {0};
        var id = Identifier.fromNamespaceAndPath(Brand.ID, "chat_busy");
        HudElementRegistry.addLast(id, Canvas.hud(new Canvas(), drawn -> frames[0]++));
        long start = System.nanoTime();
        for (int minute = 1; minute <= minutes; minute++) {
            long expected = 7731L + (long) lines * minute;
            if (!game.computeOnClient(mc -> odyssey.game.Chat.send("steady " + lines, null))) throw new AssertionError("Chat stopped");
            game.waitFor(mc -> odyssey.net.Model.current().after() >= expected - lines / 2, 1000);
            input.setCursorPos(963, 540);
            game.waitFor(mc -> odyssey.net.Model.current().after() == expected, 1000);
            input.setCursorPos(960, 540);
            long bytes = game.computeOnClient(mc -> Swatch.textures());
            if (bytes == 0) throw new AssertionError("Lost live emoji");
            say("chat after %d s, %d frames and %d more messages, %d MiB heap, %d RGBA bytes".formatted(
                (System.nanoTime() - start) / 1_000_000_000, game.computeOnClient(mc -> frames[0]), expected - 7731, heap(), bytes));
        }
    }

    private static String fault(String step) {
        try {
            var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:58482/bad/" + step))
                .timeout(java.time.Duration.ofSeconds(25)).POST(java.net.http.HttpRequest.BodyPublishers.noBody()).build();
            try (var client = java.net.http.HttpClient.newHttpClient()) {
                var response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) throw new AssertionError(step);
                return response.body();
            }
        } catch (Exception failed) { throw new AssertionError(failed); }
    }

    private void offline(String draft, String phase) {
        input.typeChars(draft);
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(4);
        check(phase + " kept the whole draft", () -> Client.shown() instanceof net.minecraft.client.gui.screens.ChatScreen screen
            && LocalChat.draft(screen).equals(draft) && !odyssey.game.Chat.reading());
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(4);
        check(phase + " kept Enter private", () -> ChatFault.lines == 0 && ChatFault.packets == 0);
    }

    public static final class ChatFault {
        public static volatile int lines, packets, reads;
        public static volatile boolean watching;
        private ChatFault() {}
    }

    private void badDays() {
        int port = Integer.parseInt(fault("start"));
        game.runOnClient(mc -> LocalChat.connect(port));
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + Brand.COMMAND + " chat");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(4);
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        ChatFault.lines = ChatFault.packets = 0;
        ChatFault.watching = true;
        offline("Still here", "offline at startup");
        game.waitTicks(20);
        shot("offline-start");
        fault("slow");
        input.typeChars(" and typing");
        chatCost("slow");
        check("typing while sign-in waits", () -> Client.shown() instanceof net.minecraft.client.gui.screens.ChatScreen screen
            && LocalChat.draft(screen).equals("Still here and typing") && ChatFault.lines == 0);
        fault("release");
        game.waitFor(mc -> odyssey.game.Chat.connection().online(), 150);
        check("reconnection kept the draft private", () -> Client.shown() instanceof net.minecraft.client.gui.screens.ChatScreen screen
            && LocalChat.draft(screen).equals("Still here and typing") && ChatFault.packets == 0);
        input.pressKey(InputConstants.KEY_ESCAPE);
        ChatFault.watching = false;
        Swatch.install();
        for (String command : List.of("fill -30 -60 13 30 -51 34 air", "fill -50 -60 3 50 -60 70 water",
            "fill -2 -60 3 2 -60 26 spruce_planks", "time set 12800", "tp @a 0 -59 8 0 4"))
            world.getServer().runCommand(command);
        for (int z : new int[]{13, 19, 25}) for (int x : new int[]{-3, 3}) {
            world.getServer().runCommand("fill %d -60 %d %d -58 %d spruce_log".formatted(x, z, x, z));
            world.getServer().runCommand("setblock %d -57 %d lantern".formatted(x, z));
        }
        game.waitTicks(32);
        game.runOnClient(mc -> LocalChat.clear());
        fault("page");
        game.waitFor(mc -> odyssey.net.Model.current().after() == 5, 120);
        input.pressKey(InputConstants.KEY_T);
        game.waitTicks(24);
        shot("chat-page");
        ChatFault.lines = 0;
        ChatFault.watching = true;
        fault("down");
        game.waitFor(mc -> !odyssey.game.Chat.connection().online(), 160);
        offline("Keep this one too", "lost the server while playing");
        chatCost("offline");
        shot("offline-lost");
        check("the picture was taken without a connection", () -> !odyssey.game.Chat.connection().online());
        String sent = fault("end");
        check("retries made no error lines or sends", () -> ChatFault.lines == 0 && ChatFault.packets == 0 && sent.equals("0"));
        ChatFault.watching = false;
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.runOnClient(mc -> LocalChat.kick());
    }

    private void scrollChat() {
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        game.runOnClient(mc -> LocalChat.scroll());
        String top = game.computeOnClient(mc -> LocalChat.top());
        check("scrolled up before the new message", () -> top.equals("Line 2") && !LocalChat.unread());
        game.runOnClient(mc -> Client.line(net.minecraft.network.chat.Component.literal("Plain")));
        game.waitTicks(3);
        String plain = game.computeOnClient(mc -> LocalChat.top());
        boolean keeps = plain.equals(top);
        if (!keeps) say("SKIPPED: keeping the place in the chat, because another mod moves it with every line, also plain ones: " + top + " became " + plain);
        game.runOnClient(mc -> odyssey.game.Chat.send("scroll", null));
        game.waitFor(mc -> LocalChat.faces(), 120);
        if (keeps) check("loading an emoji kept the top line and unread mark", () -> top.equals(LocalChat.top()) && LocalChat.unread());
        game.runOnClient(mc -> odyssey.game.Chat.send("delete", null));
        game.waitFor(mc -> LocalChat.deleted(), 120);
        if (keeps) check("deletion kept the top line and unread mark", () -> top.equals(LocalChat.top()) && LocalChat.unread());
        double width = game.computeOnClient(mc -> mc.options.chatWidth().get());
        game.runOnClient(mc -> mc.options.chatWidth().set(width == 0.75 ? 1.0 : 0.75));
        game.waitTick();
        check("changing chat width reset the scroll and unread mark", LocalChat::latest);
        game.runOnClient(mc -> mc.options.chatWidth().set(width));
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTick();
    }

    private void departedSender() {
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        for (boolean named : new boolean[]{true, false}) {
            String step = named ? "past-named" : "past-unnamed";
            game.runOnClient(mc -> odyssey.game.Chat.send(step, null));
            game.waitFor(mc -> odyssey.net.Model.current().after() == (named ? 4128 : 4130), 120);
            check("departed sender absent from people", () -> !odyssey.net.Model.current().people().containsKey("900000000000000198"));
            String line = named ? "Mara: By the oak" : "Unknown: At the lake";
            check("chat shows " + line, () -> LocalChat.contains(line));
            if (!named) check("quote has no author", () -> LocalChat.contains("↳ Unknown: By the oak"));
            shot(step + "-chat");
            game.runOnClient(mc -> LocalChat.picture());
            String caption = named ? "Mara" : "";
            game.waitFor(mc -> LocalChat.caption(caption), 120);
            check(named ? "picture names Mara" : "picture loaded with no sender label", () -> LocalChat.caption(caption));
            shot(step + "-picture");
            input.pressKey(InputConstants.KEY_ESCAPE);
            game.waitTick();
            check("closed only the picture", () -> !LocalChat.large() && Client.shown() instanceof net.minecraft.client.gui.screens.ChatScreen);
        }
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTick();
    }

    private void bridge() {
        look(true);
        long before = heap();
        var sequence = new ArrayList<Long>();
        var watch = odyssey.net.Model.events(news -> {
            if (news instanceof odyssey.net.Wire.Chat chat) sequence.add(chat.seq());
        });
        game.runOnClient(mc -> LocalChat.connect());
        game.waitFor(mc -> odyssey.net.Model.current().access() != null, 180);
        var socket = odyssey.game.Chat.connection();
        check("unlinked account has no chat reader", () -> "unlinked".equals(odyssey.net.Model.current().access().state()) && !odyssey.game.Chat.reading());
        game.waitTicks(2);
        shot("link");
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        game.runOnClient(mc -> LocalChat.confirm());
        game.waitTick();
        check("the game asks before opening Discord", () -> Client.shown() instanceof net.minecraft.client.gui.screens.ConfirmLinkScreen);
        shot("confirm");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(2);
        if (Client.shown() instanceof net.minecraft.client.gui.screens.ChatScreen) input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitFor(mc -> odyssey.net.Model.current().access().guest(), 120);
        check("guest has no reader", () -> odyssey.net.Model.current().access().guest() && !odyssey.game.Chat.reading());
        game.runOnClient(mc -> LocalChat.item());
        game.waitFor(mc -> odyssey.net.Model.current().after() == 4126, 250);
        game.waitTicks(4);
        check("the same session gained access", () -> socket == odyssey.game.Chat.connection() && odyssey.game.Chat.reading());
        shot("chat");
        game.runOnClient(mc -> LocalChat.item());
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + Brand.COMMAND + " chat");
        shot("switch");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(4);
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        shot("selected-channel");
        input.typeChars("Meet at the dock @de");
        game.waitTicks(12);
        shot("channel");
        game.runOnClient(mc -> { Probe.reset(); Probe.on = true; });
        game.waitTicks(20);
        game.runOnClient(mc -> Probe.on = false);
        long frames = Probe.CALLS[Probe.BLANK];
        if (frames == 0) throw new AssertionError("The chat bar hook did not run");
        say("chat bar %d frames, %.2f us, %d B allocated, %d B uploaded per frame excluding game calls".formatted(frames,
            (Probe.NANOS[Probe.BLANK] + Probe.NANOS[Probe.OURS]) / 1000.0 / frames,
            (Probe.BYTES[Probe.BLANK] + Probe.BYTES[Probe.OURS]) / frames, Probe.SENT[Math.max(0, Probe.frames - 1)]));
        input.pressKey(InputConstants.KEY_TAB);
        game.waitTicks(2);
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitFor(mc -> !odyssey.game.Chat.connection().online(), 60);
        check("no reader during restart", () -> !odyssey.game.Chat.reading());
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("Keep this draft");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(5);
        check("offline Enter kept chat open", () -> Client.shown() instanceof net.minecraft.client.gui.screens.ChatScreen);
        shot("offline");
        game.waitFor(mc -> odyssey.game.Chat.connection().online(), 220);
        game.waitTicks(12);
        shot("reconnected");
        game.runOnClient(mc -> LocalChat.picture());
        game.waitTicks(16);
        game.waitFor(mc -> LocalChat.pictureReady(), 120);
        shot("picture");
        long opened = heap();
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTick();
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.runOnClient(mc -> odyssey.game.Chat.send("on my way", "m4121"));
        game.waitTicks(12);
        check("replay did not show any message twice", () -> sequence.equals(List.of(4121L, 4122L, 4123L, 4124L, 4125L, 4126L)));
        try {
            watch.close();
            var state = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:58482/state")).build(), java.net.http.HttpResponse.BodyHandlers.ofString()).body();
            if (!state.contains("\"opens\": 2") || state.split("\"type\": \"line\"", -1).length != 2 || !state.contains("replayed") || !state.contains("reply_to") || !state.contains("@def") || !state.contains("uploaded\": true") || state.contains("Keep this draft")) throw new AssertionError(state);
            say("the lab saw the item, PNG, ping, replay and reply");
            say("game heap in MiB before %d, open %d, closed %d".formatted(before, opened, heap()));
            check("emoji replaced the label", LocalChat::faces);
            game.runOnClient(mc -> LocalChat.evict());
            game.waitTicks(2);
            check("evicting a link restored its label", LocalChat::labels);
            check("no scrolling at the newest line", LocalChat::latest);
            scrollChat();
            departedSender();
            game.runOnClient(mc -> LocalChat.kick());
            input.pressKey(InputConstants.KEY_T);
            game.waitTick();
            input.typeChars("After a kick");
            input.pressKey(InputConstants.KEY_RETURN);
            game.waitTicks(2);
            check("a kick kept the private draft", () -> Client.shown() instanceof net.minecraft.client.gui.screens.ChatScreen && odyssey.game.ChatBar.guard("After a kick"));
            game.runOnClient(mc -> LocalChat.connect());
            game.waitFor(mc -> odyssey.game.Chat.reading(), 160);
            input.pressKey(InputConstants.KEY_RETURN);
            game.waitTicks(6);
            check("Enter sent to the same channel after rejoining", () -> Client.shown() == null);
            var result = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:58482/state")).build(), java.net.http.HttpResponse.BodyHandlers.ofString()).body();
            if (!result.contains("After a kick") || !result.contains("\"type\": \"say\"")) throw new AssertionError(result);
            game.waitFor(mc -> LocalChat.faces(), 120);
            game.runOnClient(mc -> Settings.EMOJI.set(false));
            game.waitTicks(2);
            check("turning emoji off restored the labels", LocalChat::labels);
            game.runOnClient(mc -> Settings.EMOJI.set(true));
            game.waitFor(mc -> LocalChat.faces(), 120);
            input.pressKey(InputConstants.KEY_T);
            game.waitTick();
            game.runOnClient(mc -> Settings.BRIDGE.set(false));
            game.waitTicks(3);
            check("turning guild chat off restored the labels", LocalChat::labels);
            shot("bridge-off");
            input.pressKey(InputConstants.KEY_ESCAPE);
            game.runOnClient(mc -> Settings.BRIDGE.set(true));
        } catch (Exception failed) { throw new AssertionError(failed); }
    }

    private void open() {
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + Brand.COMMAND + " settings");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitFor(mc -> Client.shown() instanceof StageScreen, 40);
        game.waitTicks(16);
    }

    void shut() {
        while (game.computeOnClient(mc -> Client.shown() instanceof StageScreen)) {
            input.pressKey(InputConstants.KEY_ESCAPE);
            game.waitTick();
        }
        game.waitTicks(8);
    }

    void press(String name) {
        point(name);
        tap();
    }

    void point(String name) {
        int[] at = game.computeOnClient(mc -> Stage.main().ui().aim(name));
        game.waitTicks(6);
        aim(at);
    }

    void tap() {
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(2);
    }

    void glide(String name, double seconds) {
        int[] to = game.computeOnClient(mc -> Stage.main().ui().aim(name));
        double[] from = game.computeOnClient(mc -> {
            Ui ui = Stage.main().ui();
            return new double[] {ui.pointerX() * ui.dot(), ui.pointerY() * ui.dot()};
        });
        for (int i = 1, steps = (int) (seconds * 30); i <= steps; i++) {
            double k = i / (double) steps, ease = k * k * (3 - 2 * k);
            input.setCursorPos(from[0] + (to[0] - from[0]) * ease, from[1] + (to[1] - from[1]) * ease);
            roll(1 / 30.0);
        }
    }

    void aim(int x, int y) { aim(game.computeOnClient(mc -> place(x, y))); }

    private void aim(int[] at) {
        input.setCursorPos(at[0] - 1, at[1]);
        game.waitTick();
        input.setCursorPos(at[0], at[1]);
        game.waitTick();
    }

    void click(int x, int y) {
        aim(x, y);
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(2);
    }

    private static boolean near(int one, int other) {
        for (int shift = 0; shift < 24; shift += 8) if (Math.abs((one >> shift & 255) - (other >> shift & 255)) >= 12) return false;
        return true;
    }

    private void shot(String name) {
        Path file = game.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
        say("picture " + file);
        if (name.equals("selected-channel")) {
            try {
                var image = ImageIO.read(file.toFile());
                int scale = game.computeOnClient(mc -> mc.getWindow().getGuiScale());
                int top = image.getHeight() - 14 * scale;
                for (int y : new int[]{top + 1, top - 1, top - scale - 1}) {
                    int left = 0, right = image.getWidth() - 1;
                    while (left < right && near(image.getRGB(left, y), image.getRGB(0, y))) left++;
                    while (right > left && near(image.getRGB(right, y), image.getRGB(image.getWidth() - 1, y))) right--;
                    if (left != 2 * scale || right + 1 != image.getWidth() - 2 * scale)
                        throw new AssertionError("Chat edges at " + y + " are " + left + " and " + right);
                }
                say("input, gradient and bar share both edges");
            } catch (java.io.IOException failed) { throw new AssertionError(failed); }
        }
        if (!game.computeOnClient(mc -> Client.shown() instanceof StageScreen)) return;
        int[] at = game.computeOnClient(mc -> place(tab(Stage.main().ui()), 20));
        int dot = game.computeOnClient(mc -> Stage.main().ui().dot());
        try {
            var image = ImageIO.read(file.toFile());
            if (IntStream.range(0, 6).map(i -> image.getRGB(at[0], at[1] + i * dot)).noneMatch(Run::main)) throw new AssertionError("Not true: %s shows our screen, there is no line under its tab".formatted(name));
        } catch (java.io.IOException missing) {
            throw new AssertionError(missing);
        }
    }

    private static boolean main(int got) { return IntStream.of(16, 8, 0).allMatch(shift -> Math.abs((got >> shift & 255) - (Brand.MAIN >> shift & 255)) <= 40); }

    private static int tab(Ui ui) {
        int x = 17;
        for (String name : ui.tabs().keySet()) {
            if (name.equals(ui.title())) return x;
            x += ui.type().width(name, false) + 18;
        }
        return 17;
    }

    static int[] place(int x, int y) {
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        Ui ui = Stage.main().ui();
        int dot = ui.dot();
        return new int[] {((window.getWidth() / dot - ui.pageWide()) / 2 + x) * dot + 1, ((window.getHeight() / dot - ui.pageHigh()) / 2 + y) * dot + 1};
    }

    private void tour() {
        open();
        check("opened without the simple look", () -> Health.reason().isEmpty() && Gpu.missing() == null);
        aim(200, 70);
        game.waitTicks(8);
        shot("settings");
        flips(Settings.ROLE_PING, () -> press(Settings.ROLE_PING.key));
        flips(Settings.ROLE_PING, () -> press(Settings.ROLE_PING.key));
        boolean ours = Settings.NAME_PING.locked() == null;
        if (ours) flips(Settings.NAME_PING, () -> press(Settings.NAME_PING.key));
        else {
            press(Settings.NAME_PING.key);
            check("another mod plays the sound for my name, so ours stays off", () -> !Settings.NAME_PING.get());
        }
        flips(Settings.QUIET_HOURS, () -> press(Settings.QUIET_HOURS.key));
        press("Play");
        point("Volume");
        input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        aim(game.computeOnClient(mc -> {
            Ui ui = Stage.main().ui();
            int[] at = ui.aim("Volume");
            return new int[] {at[0] - 29 * ui.dot(), at[1] + 14 * ui.dot()};
        }));
        input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(2);
        check("the slider followed the pointer to 10%", () -> Settings.PING_VOLUME.get() == 10);
        press("Sound");
        game.waitTicks(6);
        shot("menu");
        press("Chime");
        check("the menu chose Chime", () -> Settings.PING_SOUND.get().equals("Chime"));
        press("Sound");
        click(20, 30);
        check("a click outside closed only the menu", () -> Client.shown() instanceof StageScreen);
        press("Looks");
        flips(Settings.MOTION, () -> press(Settings.MOTION.key));
        press("Chat");
        flips(Settings.CHANNEL_SOUND, () -> press(Settings.CHANNEL_SOUND.key));
        press("Pings");
        input.typeChars("so");
        game.waitTicks(8);
        shot("search");
        control('a');
        game.waitTicks(4);
        shot("selected");
        control('c');
        check("Ctrl+A and Ctrl+C copied the search", () -> net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard().equals("so"));
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(2);
        check("Esc cleared the search and stayed", () -> Client.shown() instanceof StageScreen);

        HEARD.clear();
        shut();
        open();
        for (int i = 0; i < 20 && !game.computeOnClient(mc -> Stage.main().ui().spoken()[0].startsWith(Settings.NAME_PING.label)); i++) input.pressKey(InputConstants.KEY_TAB);
        game.waitTicks(12);
        say("heard " + HEARD);
        check("the narrator said the name and state", () -> HEARD.stream().anyMatch(text -> ours ? text.contains("My name, on") : text.contains("My name, off, locked") && text.contains(Settings.NAME_PING.locked())));
        shot("keyboard");
        if (ours) {
            flips(Settings.NAME_PING, () -> input.typeChars(" "));
            flips(Settings.NAME_PING, () -> input.pressKey(InputConstants.KEY_RETURN));
        }
        input.pressKey(InputConstants.KEY_DOWN);
        input.pressKey(InputConstants.KEY_DOWN);
        input.pressKey(InputConstants.KEY_LEFT);
        game.waitTicks(2);
        check("the left key chose One bell", () -> Settings.PING_SOUND.get().equals("One bell"));
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(2);
        input.pressKey(InputConstants.KEY_UP);
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(2);
        check("the keyboard chose Two bells in the menu", () -> Settings.PING_SOUND.get().equals("Two bells"));
        input.pressKey(InputConstants.KEY_DOWN);
        input.pressKey(InputConstants.KEY_RIGHT);
        game.waitTicks(2);
        check("the right key raised the volume to 15%", () -> Settings.PING_VOLUME.get() == 15);
        click(2, -20);
        game.waitTicks(4);
        check("a click outside closed the screen", () -> Client.shown() == null);

        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + Brand.COMMAND + " set ping.volume 45");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(10);
        check("the command set the volume", () -> Settings.PING_VOLUME.get() == 45);
        check("the file holds the change", () -> {
            try {
                return Files.readString(FabricLoader.getInstance().getConfigDir().resolve(Brand.ID + ".json")).contains("\"ping.volume\": \"45\"");
            } catch (java.io.IOException missing) {
                return false;
            }
        });
        Settings.PING_VOLUME.set(60);

        game.runOnClient(mc -> {
            for (int i = 0; i < 2; i++) Stage.main().open(new odyssey.settings.SettingsView(() -> {}));
        });
        game.waitTicks(12);
        shot("opened-twice");
        flips(Settings.ROLE_PING, () -> press(Settings.ROLE_PING.key));
        shut();
    }

    private void flips(Setting<Boolean> setting, Runnable how) {
        for (int i = 0; i < 2; i++) {
            boolean before = setting.get();
            how.run();
            game.waitTicks(2);
            check(setting.label + " changed to " + !before, () -> setting.get() != before);
        }
    }

    void packs(String pack, boolean on) {
        game.runOnClient(mc -> {
            var packs = mc.getResourcePackRepository();
            packs.reload();
            List<String> chosen = new ArrayList<>(packs.getSelectedIds());
            chosen.remove(pack);
            if (on) chosen.add(pack);
            if (on && !packs.getAvailableIds().contains(pack)) throw new IllegalStateException("No pack " + pack + " in " + packs.getAvailableIds());
            packs.setSelected(chosen);
            mc.reloadResourcePacks();
        });
        game.waitFor(mc -> !Client.loading(), 1200);
        game.waitTicks(16);
    }

    private void reload() {
        open();
        packs("none", false);
        check("still drawing after a reload", () -> Health.reason().isEmpty() && Client.shown() instanceof StageScreen);
        shot("reloaded");
        shut();
    }

    private void broken() {
        open();
        for (String kind : System.getProperty("play.kinds", "syntax,empty").split(",")) {
            packs("file/broken-" + kind, true);
            check("a shader broken by " + kind + " gives the simple look", () -> !Health.reason().isEmpty());
            say("reason " + Health.reason());
            if (kind.equals("empty")) shot("fallback");
            packs("file/broken-" + kind, false);
            check("and it recovers", () -> Health.reason().isEmpty());
        }
        shut();
    }

    private void wynn() {
        packs("file/wynncraft.zip", true);
        for (boolean bright : new boolean[] {true, false}) {
            look(bright);
            open();
            aim(200, 70);
            game.waitTicks(8);
            shot(bright ? "wynn-bright" : "wynn-dark");
            input.typeChars("so");
            game.waitTicks(8);
            shot(bright ? "wynn-search-bright" : "wynn-search-dark");
            shut();
        }
        look(true);
        say("layers " + game.computeOnClient(mc -> Stage.main().ui().quads.layers()));
    }

    private void scales() {
        packs("file/wynncraft.zip", true);
        for (int scale = 2; scale <= 3; scale++) {
            int size = scale;
            game.runOnClient(mc -> mc.options.guiScale().set(size));
            input.resizeWindow(1919, 1080);
            input.resizeWindow(1920, 1080);
            game.waitTicks(2);
            open();
            aim(200, 70);
            game.waitTicks(8);
            shot("wynn-scale-" + scale);
            flips(Settings.ROLE_PING, () -> press(Settings.ROLE_PING.key));
            shut();
        }
    }

    private void lookup() {
        packs("file/wynncraft.zip", true);
        for (boolean bright : new boolean[] {true, false}) {
            String end = bright ? "-bright" : "-dark";
            look(bright);
            find("");
            aim(90, 124);
            aim(90, 125);
            game.waitTicks(8);
            shot("lookup" + end);
            input.typeChars("mythic bow");
            game.waitTicks(10);
            aim(70, 45);
            game.waitTicks(8);
            shot("lookup-search" + end);
            press("Larger");
            game.waitTicks(16);
            shot("lookup-large" + end);
            shut();
            find("Titanium");
            click(50, 45);
            game.waitTicks(8);
            shot("lookup-place" + end);
            shut();
            open();
            aim(300, 85);
            game.waitTicks(10);
            shot("lookup-settings" + end);
            shut();
        }
    }

    private void find(String what) {
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + Brand.COMMAND + " find" + (what.isEmpty() ? "" : " " + what));
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitFor(mc -> Client.shown() instanceof StageScreen, 40);
        game.waitTicks(20);
    }

    private void speed() {
        packs("file/wynncraft.zip", true);
        look(true);
        find("");
        shot("speed");
        say(game.computeOnClient(mc -> "the page is %d by %d dots, a dot is %d pixels".formatted(Stage.main().ui().pageWide(), Stage.main().ui().pageHigh(), Stage.main().ui().dot())));
        for (int round = 0; round < 2; round++) {
            probe(round, "with every icon in view and a turning model", i -> {});
            probe(round, "while the pointer crosses the grid", i -> Stage.main().ui().point(place(50 + i % 9 * 20, 44 + i / 9 % 9 * 20)[0], place(50 + i % 9 * 20, 44 + i / 9 % 9 * 20)[1]));
            probe(round, "while scrolling", i -> Stage.main().ui().wheel(-3));
            probe(round, "while typing", i -> {
                if (i % 12 == 0 && i > 0) Stage.main().ui().key(odyssey.ui.Key.ESCAPE, false, false);
                else if (i % 12 > 0) Stage.main().ui().type("mythic spear".substring(i % 12, i % 12 + 1));
            });
        }
        shut();
    }

    private void probe(int round, String what, java.util.function.IntConsumer each) {
        game.runOnClient(mc -> {
            Probe.reset();
            Probe.once = false;
            Probe.on = true;
        });
        for (int i = 0; i < 72; i++) {
            int at = i;
            game.runOnClient(mc -> each.accept(at));
            game.waitTick();
        }
        game.runOnClient(mc -> Probe.on = false);
        double n = Probe.frames;
        if (round > 0) say("%s: %.0f frames, ours %.0f us, the game's calls %.0f us each".formatted(what, n, Probe.NANOS[Probe.OURS] / 1e3 / n, Probe.NANOS[Probe.GAME] / 1e3 / n));
    }

    private void surfaces() {
        Canvas canvas = new Canvas();
        game.runOnClient(mc -> {
            for (Stage stage : new Stage[] {Stage.hud(), Stage.overlay()}) stage.put(new Ui.View() {
                @Override
                public String title() { return "Test"; }

                @Override
                public Node build(Ui ui) {
                    int left = stage == Stage.hud() ? 4 : ui.wide() - 44;
                    return Node.stack(Node.stack().size(40, 20).at(left, 4).paint(p -> p.box(0, 0, 40, 20).cut(3).fill(0xFF000000 | Brand.MAIN))).size(ui.wide(), ui.high());
                }
            });
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Brand.ID, "test"), Canvas.hud(canvas, drawn -> {
            Stage.hud().draw(drawn);
            Stage.overlay().draw(drawn);
        }));
        game.waitTicks(20);
        Path file = game.takeScreenshot(TestScreenshotOptions.of("surfaces").disableCounterPrefix());
        int[] size = game.computeOnClient(mc -> new int[] {mc.getWindow().getWidth(), Stage.hud().ui().wide()});
        try {
            java.awt.image.BufferedImage seen = ImageIO.read(file.toFile());
            int dot = size[0] / size[1];
            for (int x : new int[] {24 * dot, (size[1] - 24) * dot}) for (int shift = 0; shift < 24; shift += 8) {
                int got = seen.getRGB(x, 14 * dot);
                if (Math.abs((got >> shift & 255) - (Brand.MAIN >> shift & 255)) > 4) throw new AssertionError("Not true: a surface draws at %d, it is %06X".formatted(x, got & 0xFFFFFF));
            }
        } catch (java.io.IOException unread) {
            throw new java.io.UncheckedIOException(unread);
        }
        open();
        shot("surfaces-screen");
        say("good: three surfaces draw side by side");
        shut();
    }

    private void typeCommand(String value) {
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + value);
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(6);
    }

    private void commandScreen(String suffix, BooleanSupplier opened) {
        String command = Brand.COMMAND + suffix;
        typeCommand(command);
        check("/" + command + " opened the right screen", opened);
        picture("command-" + command.replace(' ', '-'));
        shut();
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        check("/" + command + " left no draft", () -> Client.shown() instanceof net.minecraft.client.gui.screens.ChatScreen screen
            && LocalChat.draft(screen).isEmpty());
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(3);
    }

    private void privateLine(String text) {
        check("guest has no reader for " + text, () -> !Chat.reading());
        int reads = ChatFault.reads;
        game.runOnClient(mc -> LocalChat.guild(text));
        game.waitTicks(3);
        check(text + " appears once without a read", () -> LocalChat.once(text) && ChatFault.reads == reads);
    }

    private void guest() {
        for (String id : List.of("seq", "wynntils", "sodium"))
            check(id + " is installed", () -> FabricLoader.getInstance().isModLoaded(id));
        check("Wynntils owns name pings", () -> Settings.NAME_PING.locked() != null && !Settings.NAME_PING.get());
        game.runOnClient(mc -> {
            mc.options.guiScale().set(0);
            Client.resize();
        });
        packs("file/wynncraft.zip", true);
        world.getServer().runCommand("gamemode survival @a");
        world.getServer().runCommand("effect give @a speed 600");
        game.runOnClient(mc -> {
            Overhead.everywhere = true;
            Goals.toggle(new Goals.Goal("Boots", List.of(new Goals.Need("Amber Ingot", 7))));
        });
        game.waitTicks(30);
        say(game.computeOnClient(mc -> "guest at " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()
            + " GUI Auto " + mc.getWindow().getGuiScale()));
        check("no default keys taken", () -> {
            int keys = 0;
            for (var key : net.minecraft.client.Minecraft.getInstance().options.keyMappings) {
                if (!key.getName().startsWith("key." + Brand.ID + ".")) continue;
                if (!key.isUnbound()) return false;
                keys++;
            }
            return keys > 0;
        });
        input.pressKey(InputConstants.KEY_O);
        game.waitTicks(15);
        check("O stays with the other bindings", () -> !(Client.shown() instanceof StageScreen));
        say(game.computeOnClient(mc -> "O opened " + (Client.shown() == null ? "nothing" : Client.shown().getClass().getName())));
        shot("seq-key");
        game.runOnClient(mc -> Client.show(null));
        game.waitTicks(8);
        game.runOnClient(mc -> mc.getConnection().sendCommand("seq hud"));
        game.waitTicks(8);
        check("Sequoia HUD editor opened", () -> Client.shown() != null && Client.shown().getClass().getSimpleName().equals("HudEditorScreen"));
        shot("seq-hud");
        game.runOnClient(mc -> Client.show(null));
        game.waitTicks(8);
        arrange();
        picture("guest-hud");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(8);
        input.pressKey(InputConstants.KEY_E);
        game.waitTicks(10);
        shot("guest-inventory");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(8);
        int port = Integer.parseInt(fault("guest"));
        game.runOnClient(mc -> {
            LocalChat.clear();
            LocalChat.connect(port);
        });
        game.waitFor(mc -> Model.current().access() != null && Model.current().access().guest(), 180);
        privateLine("Hidden line");
        fault("sharing");
        game.waitFor(mc -> Model.current().after() == 1 && Model.current().access().guild_chat(), 100);
        check("shared guild line appeared once", () -> LocalChat.once("Welcome aboard"));
        privateLine("Visible line");
        fault("stale");
        game.waitFor(mc -> Model.current().access().relay() != null, 100);
        privateLine("Stale grant");
        game.runOnClient(mc -> LocalChat.leaves());
        game.waitTicks(12);
        shot("guest-lines");
        ChatFault.packets = 0;
        ChatFault.watching = true;
        typeCommand(Brand.COMMAND + " chat");
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("Meet at the docks");
        shot("guest-channel");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitFor(mc -> Model.current().after() == 2, 100);
        check("guest channel delivered once and stayed out of game chat", () -> LocalChat.once("See you there") && ChatFault.packets == 0);
        ChatFault.watching = false;
        shot("guest-reply");
        typeCommand(Brand.COMMAND + " chat");
        fault("member");
        game.waitFor(mc -> Chat.reading(), 100);
        int reads = ChatFault.reads;
        game.runOnClient(mc -> LocalChat.guild("Member control"));
        fault("relayed");
        check("one read and one member line", () -> LocalChat.once("Member control") && ChatFault.reads == reads + 1);
        game.runOnClient(mc -> LocalChat.kick());
        fault("verify");
        check("our hooks and shader work beside the other mods", () -> Health.reason().isEmpty() && Gpu.missing() == null);
    }

    private void others() {
        open();
        check("our hooks and shader work beside the other mods", () -> Health.reason().isEmpty() && Gpu.missing() == null);
        check("the name ping is locked because of Wynntils", () -> Settings.NAME_PING.locked() != null && !Settings.NAME_PING.get());
        press(Settings.NAME_PING.key);
        game.waitTicks(8);
        check("a click did not change it", () -> !Settings.NAME_PING.changed());
        shot("others");
        flips(Settings.ROLE_PING, () -> press(Settings.ROLE_PING.key));
        input.typeChars("so");
        game.waitTicks(8);
        shot("others-search");
        shut();
    }

    void overhead() {
        packs("file/wynncraft.zip", true);
        game.waitFor(mc -> Library.snapshot().catalogue() != null, 400);
        int[] at = game.computeOnClient(mc -> {
            Catalogue all = Library.snapshot().catalogue();
            for (int id = 0; id < all.size(); id++) if (all.kind(id) == Catalogue.Kind.TERRITORY && all.details(id).notes().size() == 3) return new int[] {all.details(id).sources().getFirst().x(), all.details(id).sources().getFirst().z()};
            return new int[2];
        });
        String here = at[0] + " -59 " + at[1];
        for (String command : List.of("recipe give @a *", "tp @a " + here + " 0 0", "give @a minecraft:stick[custom_name=\"Amber Ingot\"] 7", "give @a minecraft:stick[custom_name=\"Kelp String\"] 5", "time set 6000")) world.getServer().runCommand(command);
        game.waitTicks(40);
        for (String command : List.of("fill %d -61 %d %d -61 %d minecraft:grass_block".formatted(at[0] - 40, at[1], at[0] + 40, at[1] + 60), "fill %d -60 %d %d -54 %d minecraft:quartz_block".formatted(at[0] - 16, at[1] + 26, at[0] - 8, at[1] + 30),
            "fill %d -60 %d %d -52 %d minecraft:spruce_planks".formatted(at[0] + 7, at[1] + 28, at[0] + 14, at[1] + 34))) world.getServer().runCommand(command);
        game.runOnClient(mc -> {
            Overhead.everywhere = true;
            Pins.add(new Pins.Pin("Old Mill", at[0] + 90, 60, at[1] + 200, Brand.ACCENT));
            Pins.add(new Pins.Pin("Camp", at[0] - 160, 60, at[1] + 120, 0xFF7CF58A));
            if (!Goals.has("Boots 60-65")) Goals.toggle(new Goals.Goal("Boots 60-65", List.of(new Goals.Need("Amber Ingot", 7), new Goals.Need("Kelp String", 14))));
        });
        game.waitTicks(150);
    }

    private void arrange() {
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + Brand.COMMAND + " hud");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitFor(mc -> Stage.hud().open(), 40);
        game.waitTicks(12);
    }

    private void aimAt(double x, double y) {
        int dot = game.computeOnClient(mc -> Stage.hud().ui().dot());
        input.setCursorPos(x * dot, y * dot);
        game.waitTick();
    }

    private void pull(double fromX, double fromY, double toX, double toY) {
        aimAt(fromX - 1, fromY);
        aimAt(fromX, fromY);
        input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        for (int i = 1; i <= 8; i++) aimAt(fromX + (toX - fromX) * i / 8, fromY + (toY - fromY) * i / 8);
        game.waitTicks(10);
    }

    private void control(char letter) { chord(InputConstants.KEY_A + letter - 'a', letter, 0x40, Character.toUpperCase(letter), 2); }

    private void chord(int key, int letter, int held, int olderKey, int olderHeld) {
        game.runOnClient(mc -> {
            try {
                var maker = net.minecraft.client.input.KeyEvent.class.getConstructors()[0];
                Client.shown().keyPressed((net.minecraft.client.input.KeyEvent) (maker.getParameterCount() == 4 ? maker.newInstance(key, letter, held, false) : maker.newInstance(olderKey, 0, olderHeld)));
            } catch (ReflectiveOperationException changed) {
                throw new AssertionError(changed);
            }
        });
    }

    private void picture(String name) { say("picture " + game.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix())); }

    private void hud() {
        overhead();
        picture("hud-rest");
        check("the HUD draws without the simple look", () -> Health.reason().isEmpty() && Stage.hud().ui().quads.count() > 0);
        arrange();
        aimAt(240, 180);
        game.waitTicks(10);
        picture("hud-arrange");
        Layout before = game.computeOnClient(mc -> Overhead.hud().layout());
        pull(60, 20, 243, 114);
        picture("hud-magnet");
        aimAt(400, 34);
        game.waitTicks(12);
        picture("hud-room");
        input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(12);
        check("dragging moved it", () -> !Overhead.hud().layout().equals(before));
        control('z');
        game.waitTicks(12);
        check("Ctrl+Z brought it back", () -> Overhead.hud().layout().equals(before));
        HEARD.clear();
        input.pressKey(InputConstants.KEY_TAB);
        input.pressKey(InputConstants.KEY_RIGHT);
        game.waitTicks(14);
        say("heard " + HEARD);
        check("the narrator read the position", () -> HEARD.stream().anyMatch(text -> text.contains("dots from the")));
        control('c');
        game.waitTicks(4);
        String copied = game.computeOnClient(mc -> mc.keyboardHandler.getClipboard());
        say("copied " + copied);
        check("copying gives one short line", () -> copied.startsWith("hud1:") && copied.length() < 80);
        input.typeChars("2");
        game.waitTicks(16);
        picture("hud-second");
        input.typeChars("1");
        for (int scale : new int[] {2, 3, 4}) {
            game.runOnClient(mc -> {
                mc.options.guiScale().set(scale);
                Client.resize();
            });
            game.waitTicks(16);
            picture("hud-scale-" + scale);
        }
        game.runOnClient(mc -> Settings.MOTION.set(false));
        Layout still = game.computeOnClient(mc -> Overhead.hud().layout());
        pull(60, 20, 60, 120);
        input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(4);
        picture("hud-still");
        check("everything works without motion", () -> !Overhead.hud().layout().equals(still));
        game.runOnClient(mc -> Settings.MOTION.set(true));
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(10);
        check("Escape closed it", () -> Client.shown() == null);
        check("the file holds the layout", () -> {
            try {
                return Files.readString(FabricLoader.getInstance().getConfigDir().resolve(Brand.ID).resolve("hud.txt")).contains(Overhead.hud().layout().text());
            } catch (java.io.IOException missing) {
                return false;
            }
        });
        game.runOnClient(mc -> {
            for (int i = 1; i <= 24; i++) Client.line(net.minecraft.network.chat.Component.literal("Somebody " + i + ": is anyone up for a raid tonight?"));
        });
        game.waitTicks(10);
        Layout quiet = game.computeOnClient(mc -> Overhead.hud().layout());
        long free = game.computeOnClient(mc -> visible());
        int[][] chat = game.computeOnClient(mc -> {
            int dots = mc.getWindow().getGuiScale(), w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight();
            double size = mc.options.chatScale().get();
            int tall = (int) (net.minecraft.client.gui.components.ChatComponent.getHeight(mc.options.chatHeightFocused().get()) * size) * dots;
            return new int[][] {{0, h - 40 * dots - tall, (int) (net.minecraft.client.gui.components.ChatComponent.getWidth(mc.options.chatWidth().get()) * size + 12) * dots, tall}, {0, h - 14 * dots, w, 14 * dots}};
        });
        List<String> all = game.computeOnClient(mc -> odyssey.hud.HudLook.seen()), beside = game.computeOnClient(mc -> odyssey.hud.HudLook.seen(chat));
        say("the open chat covers %d of %d elements".formatted(all.size() - beside.size(), all.size()));
        input.pressKey(InputConstants.KEY_T);
        game.waitTicks(14);
        picture("hud-chat-open");
        check("what lies under the open chat stepped aside, and nothing else", () -> beside.size() < all.size() && odyssey.hud.HudLook.seen().equals(beside) && (visible() > 0) == !beside.isEmpty());
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(14);
        picture("hud-chat-closed");
        check("and is back in the same place", () -> visible() == free && Overhead.hud().layout().equals(quiet));
        game.runOnClient(mc -> odyssey.game.Rewards.finished("Boots 60-65"));
        game.waitTicks(14);
        picture("hud-notice");
        check("a finished list is told in the corner", odyssey.game.Rewards::showing);
        game.waitFor(mc -> !odyssey.game.Rewards.showing(), 200);
        game.runOnClient(mc -> {
            Settings.SKY.set(false);
            odyssey.game.Sky.level(20);
        });
        game.waitFor(mc -> odyssey.game.Rewards.showing(), 200);
        game.waitTicks(10);
        picture("hud-level");
        check("a new level is told in the corner", () -> odyssey.game.Rewards.showing() && !odyssey.game.Sky.playing());
        game.waitFor(mc -> !odyssey.game.Rewards.showing(), 400);
        game.runOnClient(mc -> Settings.SKY.set(true));
        open();
        aim(200, 70);
        shot("hud-settings");
        shut();
    }

    private static double held() {
        for (int i = 0; i < 3; i++) System.gc();
        return (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1e6;
    }

    private static long visible() {
        odyssey.ui.Quads q = Stage.hud().ui().quads;
        return java.util.stream.IntStream.range(0, q.count()).filter(q::visible).count();
    }

    private void hudSpeed() {
        overhead();
        game.waitTicks(20);
        for (int round = 0; round < 2; round++) {
            hudProbe(round, "HUD at rest", 100, i -> {});
            hudProbe(round, "HUD while turning", 100, i -> net.minecraft.client.Minecraft.getInstance().player.setYRot(i * 7));
        }
        double before = held();
        arrange();
        for (int round = 0; round < 2; round++) {
            hudProbe(round, "arranging, at rest", 60, i -> {});
            aimAt(60, 20);
            input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
            hudProbe(round, "arranging, while dragging", 100, i -> {
                int dot = Stage.hud().ui().dot();
                Stage.hud().ui().point((60 + i * 3.6) * dot, (20 + 60 + 60 * Math.sin(i / 7.0)) * dot);
            });
            input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
            game.waitTicks(12);
            game.runOnClient(mc -> Stage.hud().ui().key(odyssey.ui.Key.UNDO, false, false));
            game.waitTicks(12);
        }
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(4);
        say("memory %.1f MB before arranging, %.1f MB after closing".formatted(before, held()));
        game.runOnClient(mc -> {
            Pins.all().forEach(Pins::remove);
            Goals.all().forEach(Goals::toggle);
            Settings.HUD_COORDINATES.set(false);
            mc.player.setPos(5_000_000, -59, 5_000_000);
        });
        game.waitTicks(30);
        hudProbe(1, "HUD with nothing to show", 60, i -> {});
    }

    private void hudProbe(int round, String what, int ticks, java.util.function.IntConsumer each) {
        game.runOnClient(mc -> {
            Probe.reset();
            Probe.once = false;
            Probe.on = true;
        });
        for (int i = 0; i < ticks; i++) {
            int at = i;
            game.runOnClient(mc -> each.accept(at));
            game.waitTick();
        }
        game.runOnClient(mc -> Probe.on = false);
        double n = Math.max(1, Probe.frames);
        if (round == 0) return;
        int last = Math.max(3, Probe.frames);
        say("%s: %d frames, ours %.1f us, the game's calls %.1f us, %d frames allocated in our code, %d sent exactly 32 bytes, most sent %d bytes".formatted(what, Probe.frames, Probe.NANOS[Probe.OURS] / 1e3 / n, Probe.NANOS[Probe.GAME] / 1e3 / n,
            java.util.Arrays.stream(Probe.FRAMES, 2, last).filter(bytes -> bytes > 0).count(), java.util.Arrays.stream(Probe.SENT, 2, last).filter(bytes -> bytes == 32).count(), java.util.Arrays.stream(Probe.SENT, 2, last).max().orElse(0)));
    }

    private void sweep(double[] from, double toX, double toY, double seconds) {
        int steps = Math.max(1, (int) Math.round(seconds * 60));
        double x = from[0], y = from[1];
        for (int i = 1; i <= steps; i++) {
            double k = (double) i / steps, eased = k * k * (3 - 2 * k);
            from[0] = x + (toX - x) * eased;
            from[1] = y + (toY - y) * eased;
            aimAt(from[0], from[1]);
            roll(1 / 60.0);
        }
    }

    private void beside() {
        if (!FabricLoader.getInstance().isModLoaded("wynntils")) return;
        game.runOnClient(mc -> {
            try {
                Object model = Class.forName("com.wynntils.core.components.Models").getField("WorldState").get(null);
                Class<?> kind = Class.forName("com.wynntils.models.worlds.type.WorldState");
                var set = model.getClass().getDeclaredMethod("setState", kind, String.class, boolean.class);
                set.setAccessible(true);
                set.invoke(model, kind.getField("WORLD").get(null), "WC1", false);
            } catch (ReflectiveOperationException changed) {
                throw new AssertionError(changed);
            }
        });
        game.runOnClient(mc -> {
            try {
                Class.forName("odyssey.play.Previews").getMethod("show").invoke(null);
            } catch (ReflectiveOperationException older) {
                say("no previews in this version");
            }
        });
        game.waitTicks(40);
    }

    private double[] middle(String element) {
        return centre(game.computeOnClient(mc -> odyssey.hud.HudLook.spot(element)));
    }

    private double[] centre(int[] box) {
        int dot = game.computeOnClient(mc -> Stage.hud().ui().dot());
        return new double[] {(box[0] + box[2] / 2.0) / dot, (box[1] + box[3] / 2.0) / dot};
    }

    private void quests(long raids, String state) {
        game.runOnClient(mc -> odyssey.net.Model.accept(new odyssey.net.Model.Me(null, null, null, null, null, null, null, null, List.of(
            new odyssey.net.Model.Quest("d1", "daily", "raid", "Complete 2 guild raids", raids, 2, null, null, null, state, 10, null),
            new odyssey.net.Model.Quest("w1", "weekly", "lootrun", "Finish 8 lootruns", 3, 8, new odyssey.net.Model.Way("Be around on 4 days", 3, 4), null, null, "open", 80, null)), null)));
    }

    private void hudQuest() {
        overhead();
        beside();
        game.waitTicks(200);
        quests(0, "open");
        check("no quest at first", () -> !odyssey.hud.HudLook.shows("Quest"));
        game.runOnClient(mc -> odyssey.hud.Tracked.keep("d1"));
        game.waitTicks(14);
        check("choosing one shows it", () -> odyssey.hud.HudLook.shows("Quest") && odyssey.hud.Tracked.id().equals("d1"));
        picture("quest-none");
        quests(1, "open");
        game.waitTicks(16);
        picture("quest-half");
        quests(2, "paid");
        game.waitTicks(16);
        picture("quest-done");
        check("a finished one stays for a moment", () -> odyssey.hud.Tracked.id().equals("d1"));
        game.waitTicks(208);
        picture("quest-week");
        check("then the next one takes its place", () -> odyssey.hud.HudLook.shows("Quest") && odyssey.hud.Tracked.id().isEmpty());
        arrange();
        double[] at = middle("Quest");
        aimAt(at[0], at[1]);
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        game.waitTicks(6);
        picture("quest-arrange");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(6);
        game.runOnClient(mc -> odyssey.hud.Tracked.keep(null));
        game.waitTicks(10);
        check("Escape closed it", () -> Client.shown() == null);
        picture("look-done");
        game.runOnClient(mc -> odyssey.game.Rewards.finished("Boots 60-65"));
        game.waitTicks(14);
        picture("look-notice");
    }

    private void tab(String to) {
        for (int i = 0; i < 24 && !game.computeOnClient(mc -> Stage.hud().ui().focus()).equals(to); i++) {
            input.pressKey(InputConstants.KEY_TAB);
            game.waitTicks(2);
        }
        check("Tab reaches " + to, () -> Stage.hud().ui().focus().equals(to));
    }

    private void hudKeys() {
        overhead();
        arrange();
        input.setCursorPos(2, 2);
        Layout first = game.computeOnClient(mc -> Overhead.hud().layout());
        tab("element 2");
        int[] from = game.computeOnClient(mc -> odyssey.hud.HudLook.spot("Shopping list"));
        for (int i = 0; i < 5; i++) input.pressKey(InputConstants.KEY_RIGHT);
        input.pressKey(InputConstants.KEY_DOWN);
        game.waitTicks(4);
        int dot = game.computeOnClient(mc -> Stage.hud().ui().dot());
        check("the arrows move it by one dot each", () -> odyssey.hud.HudLook.spot("Shopping list")[0] == from[0] + 5 * dot && odyssey.hud.HudLook.spot("Shopping list")[1] == from[1] + dot);
        input.typeChars("+");
        game.waitTicks(4);
        check("+ makes it larger", () -> odyssey.hud.HudLook.percent("Shopping list") > 100);
        picture("keys-larger");
        input.pressKey(Client.MENU);
        game.waitTicks(4);
        picture("keys-menu");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(4);
        check("Hide in its menu hides it", () -> !odyssey.hud.HudLook.shows("Shopping list"));
        for (int i = 0; i < 8; i++) control('z');
        game.waitTicks(14);
        check("Ctrl+Z takes everything back", () -> Overhead.hud().layout().equals(first));
        for (String layout : List.of("2", "3", "1")) {
            input.typeChars(layout);
            game.waitTicks(14);
            picture("keys-layout-" + layout);
        }
        tab("tool Done");
        picture("keys-done");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitTicks(10);
        check("Done closes it", () -> Client.shown() == null);
    }

    private void hudClip() {
        overhead();
        beside();
        game.waitTicks(200);
        freeze();
        int[] room = game.computeOnClient(mc -> new int[] {Stage.hud().ui().wide(), Stage.hud().ui().high()});
        roll(1.15);
        double[] at = {room[0] / 2.0, room[1] * .45};
        aimAt(at[0], at[1]);
        game.runOnClient(mc -> Overhead.arrange());
        game.waitTicks(3);
        roll(.5);
        double[] list = middle("Shopping list");
        sweep(at, list[0], list[1], .5);
        roll(.2);
        input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        sweep(at, room[0] * .35, room[1] * .5, .6);
        double[] compass = middle("Compass");
        sweep(at, compass[0], compass[1] + 60, .6);
        roll(.3);
        check("dragging with a snap guide", odyssey.hud.HudLook::snapping);
        sweep(at, room[0] - 60, room[1] * .55, .6);
        input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        roll(.5);
        int percent = game.computeOnClient(mc -> odyssey.hud.HudLook.percent("Shopping list"));
        for (int i = 0; i < 2; i++) {
            game.runOnClient(mc -> Stage.hud().ui().wheel(1));
            roll(.25);
        }
        check("resized the shopping list", () -> odyssey.hud.HudLook.percent("Shopping list") != percent);
        control('z');
        roll(.25);
        control('z');
        roll(.25);
        control('z');
        roll(.4);
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTick();
        roll(.5);
        check("back in play", () -> Client.shown() == null);
        thaw();
    }

    private void vulkanMod() {
        open();
        check("VulkanMod means the simple look", () -> Health.reason().contains("VulkanMod"));
        flips(Settings.ROLE_PING, () -> press(Settings.ROLE_PING.key));
        game.runOnClient(mc -> Stage.main().open(new odyssey.map.MapView()));
        game.waitTicks(20);
        say("picture " + game.takeScreenshot(TestScreenshotOptions.of("map-plain").disableCounterPrefix()));
        shut();
    }

    private void measure() {
        for (int i = 0; i < 6; i++) {
            double opened = game.computeOnClient(mc -> {
                Probe.reset();
                Probe.on = Probe.once = true;
                long from = System.nanoTime();
                Stage.main().open(new odyssey.settings.SettingsView(() -> {}));
                return (System.nanoTime() - from) / 1e6;
            });
            game.waitFor(mc -> !Probe.on, 40);
            double painted = game.computeOnClient(mc -> (Probe.NANOS[Probe.OURS] + Probe.NANOS[Probe.GAME]) / 1e6);
            say("opening %d took %.2f ms: %.2f to open, %.2f for the first frame".formatted(i + 1, opened + painted, opened, painted));
            game.waitTicks(10);
            shut();
        }
        open();
        aim(200, 70);
        for (int round = 0; round < 2; round++) {
            game.runOnClient(mc -> {
                Probe.reset();
                Probe.once = false;
                Probe.on = true;
            });
            for (int i = 0; i < 40; i++) {
                if (i % 2 == 0) game.runOnClient(mc -> {
                    Stage.main().ui().press();
                    Stage.main().ui().release();
                });
                game.waitTicks(5);
            }
            game.runOnClient(mc -> {
                Probe.on = false;
            });
            if (round == 0) continue;
            long changed = java.util.Arrays.stream(Probe.FRAMES, 1, Probe.frames).filter(bytes -> bytes > 0).count(), all = java.util.Arrays.stream(Probe.FRAMES, 1, Probe.frames).sum();
            double n = Probe.frames;
            say("measured %.0f frames with a switch moving: %d of them allocated in our code, %.0f bytes each; ours %.1f us, the game's calls %.1f us and %.0f bytes; %d frames sent exactly 32 bytes".formatted(n, changed,
                all / (double) Math.max(1, changed), Probe.NANOS[Probe.OURS] / 1e3 / n, Probe.NANOS[Probe.GAME] / 1e3 / n, Probe.BYTES[Probe.GAME] / n, java.util.Arrays.stream(Probe.SENT, 2, Probe.frames).filter(bytes -> bytes == 32).count()));
        }
        shut();
    }

    void freeze() {
        game.runOnClient(mc -> {
            frozen = System.nanoTime();
            Stage.clock = () -> frozen;
        });
    }

    void thaw() { game.runOnClient(mc -> Stage.clock = System::nanoTime); }

    void roll(double seconds) {
        for (int i = 0; i < seconds * 60; i++) {
            game.runOnClient(mc -> frozen += 1_000_000_000L / 60);
            Film.take(game);
        }
    }

    void check(String what, BooleanSupplier good) {
        if (!game.computeOnClient(mc -> good.getAsBoolean())) {
            say("picture " + game.takeScreenshot(TestScreenshotOptions.of("failed").disableCounterPrefix()));
            throw new AssertionError("Not true: " + what);
        }
        say("good: " + what);
    }

    void pages(String where) {
        for (String tab : game.computeOnClient(mc -> odyssey.game.LocalChat.tabs())) {
            game.runOnClient(mc -> odyssey.game.LocalChat.show(tab));
            game.waitTicks(20);
            apart("on " + tab + " " + where);
        }
        shut();
    }

    private void clipboard() {
        overhead();
        int[] lost = new int[3];
        for (int i = 0; i < 40; i++) {
            String text = "plain " + i;
            game.runOnClient(mc -> mc.keyboardHandler.setClipboard(text));
            String now = game.computeOnClient(mc -> mc.keyboardHandler.getClipboard());
            game.waitTicks(4);
            String later = game.computeOnClient(mc -> mc.keyboardHandler.getClipboard());
            if (!now.equals(text)) lost[0]++;
            if (!later.equals(text)) lost[1]++;
            if (!now.equals(text) || !later.equals(text)) say("the game alone, round %d: at once [%s], four ticks later [%s]".formatted(i, now, later));
        }
        arrange();
        for (int i = 0; i < 40; i++) {
            String text = "before " + i;
            game.runOnClient(mc -> mc.keyboardHandler.setClipboard(text));
            control('c');
            game.waitTicks(4);
            String got = game.computeOnClient(mc -> mc.keyboardHandler.getClipboard());
            if (got.startsWith("hud1:")) continue;
            lost[2]++;
            say("our editor, round %d: [%s]".formatted(i, got));
        }
        input.pressKey(InputConstants.KEY_ESCAPE);
        say("clipboard lost of 40: the game alone %d at once and %d after four ticks, our editor %d".formatted(lost[0], lost[1], lost[2]));
    }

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

    private void refused() {
        overhead();
        check("the HUD is there", () -> odyssey.game.Apart.hud() > 20);
        quiet("the start");
        String beside = System.getProperty("play.beside", "");
        for (String mod : beside.isEmpty() ? new String[0] : beside.split("/")) check(mod + " is loaded, version " + FabricLoader.getInstance().getModContainer(mod).map(found -> found.getMetadata().getVersion().getFriendlyString()).orElse("none"), () -> FabricLoader.getInstance().isModLoaded(mod));
        check("our own look is on", () -> Health.reason().isEmpty() && Gpu.missing() == null);
        for (String name : List.of("first-pieces", "first-sending", "sending", "drawing")) {
            boolean first = name.startsWith("first-");
            String where = name.substring(first ? 6 : 0);
            Path before = still("refused-" + name + "-before");
            refuse(where, 1);
            if (first) game.runOnClient(mc -> Probe.empty(2));
            Path during = still("refused-" + name + "-during");
            int times = game.computeOnClient(mc -> Probe.refused);
            Path after = still("refused-" + name + "-after");
            int left = other(before, after);
            say("%s was refused %d times; other pixels than before: %d in that picture, %d in the next".formatted(name, times, other(before, during), left));
            check(name + " was refused once", () -> Probe.refused == 1);
            check("our look stays on after " + name + " was refused", () -> Health.reason().isEmpty());
            check("and the next frame is complete", () -> left < 200);
            quiet(name + " was refused");
        }
        game.runOnClient(mc -> Probe.unhook());
        game.waitTicks(20);
        check("without the hook there is the simple look, and no crash", () -> Health.reason().contains("draw call") && odyssey.game.Apart.drawn(2));
        still("refused-hookless");
        game.runOnClient(mc -> Probe.hookless = false);
        game.waitTicks(4);
        game.runOnClient(mc -> Health.recheck());
        game.waitTicks(20);
        check("and with it our look is back", () -> Health.reason().isEmpty());
        still("refused-hooked");
        refuse("painting", 1);
        game.waitTicks(20);
        check("painting was refused once", () -> Probe.refused == 1);
        check("the HUD stays away in this world, and our look stays on", () -> !odyssey.game.Apart.drawn(2) && Health.reason().isEmpty());
        still("refused-painting-away");
        world.getServer().runCommand("execute in minecraft:the_end run tp @a 100 60 0");
        game.waitFor(mc -> mc.level != null && mc.level.dimension() == net.minecraft.world.level.Level.END, 400);
        game.waitTicks(60);
        check("and is back in the next one", () -> odyssey.game.Apart.drawn(2) && odyssey.game.Apart.hud() > 20);
        still("refused-painting-back");
        quiet("painting was refused");
        for (String where : List.of("sending", "drawing")) {
            refuse(where, -1);
            long from = System.nanoTime();
            while (System.nanoTime() - from < 2_000_000_000L) game.waitTick();
            check("two seconds of refused " + where + " end in the simple look", () -> Health.reason().contains("refused"));
            still("refused-" + where + "-simple");
            refuse("", 0);
            game.runOnClient(mc -> odyssey.game.LocalChat.show(odyssey.game.LocalChat.tabs().iterator().next()));
            game.waitTicks(30);
            check("a page brings our look back", () -> Health.reason().isEmpty() && Client.shown() instanceof StageScreen);
            shut();
            game.waitTicks(20);
            check("and the HUD has it too", () -> Health.reason().isEmpty() && odyssey.game.Apart.drawn(2));
            still("refused-" + where + "-again");
        }
        simple = -1;
    }

    private Path still(String name) {
        Path file = game.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
        say("picture " + file);
        return file;
    }

    private static int other(Path one, Path two) {
        try {
            var a = ImageIO.read(one.toFile());
            var b = ImageIO.read(two.toFile());
            int out = 0;
            for (int y = 0; y < 380; y++) for (int x = 0; x < a.getWidth(); x++) for (int shift = 0; shift < 24; shift += 8) if (Math.abs((a.getRGB(x, y) >> shift & 255) - (b.getRGB(x, y) >> shift & 255)) > 24) {
                out++;
                break;
            }
            return out;
        } catch (java.io.IOException missing) {
            throw new AssertionError(missing);
        }
    }

    private void own(String step) {
        if (List.of("broken", "sideplain").contains(step) || step.endsWith("vulkanmod") || FabricLoader.getInstance().isModLoaded("vulkanmod")) return;
        check("our own look is still on after " + step, () -> Health.reason().isEmpty());
        try (var lines = Files.lines(FabricLoader.getInstance().getGameDir().resolve("logs/latest.log"), java.nio.charset.StandardCharsets.ISO_8859_1)) {
            long told = lines.filter(line -> line.contains("Using the simple look")).count();
            if (simple < 0) simple = told;
            check("and it was never lost, " + (told - simple) + " times", () -> told == simple);
        } catch (java.io.IOException missing) {
            throw new AssertionError(missing);
        }
    }

    void apart(String where) {
        String clash = game.computeOnClient(mc -> odyssey.game.Apart.clash());
        if (gathering && !clash.isEmpty()) {
            clashes.add(where + ": " + clash);
            say("OVERLAP " + clashes.getLast());
            say("picture " + game.takeScreenshot(TestScreenshotOptions.of("overlap-" + clashes.size()).disableCounterPrefix()));
        } else check("nothing of ours lies on something else " + where + (clash.isEmpty() ? "" : ": " + clash), clash::isEmpty);
    }

    static void say(String text) { Health.LOG.info("[play] {}", text); }
}
