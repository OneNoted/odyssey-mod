package odyssey.play;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CloudStatus;
import odyssey.game.Health;
import odyssey.game.LocalChat;
import odyssey.game.Rewards;
import odyssey.game.Sky;
import odyssey.game.Stage;
import odyssey.game.StageScreen;
import odyssey.level.Progress;
import odyssey.platform.Client;
import odyssey.platform.SkyGpu;
import odyssey.platform.Stopwatch;
import odyssey.play.mixin.SkyCount;
import odyssey.settings.Settings;

@SuppressWarnings("UnstableApiUsage")
final class SkyRun {
    private static final String[] NAMES = {"gas", "body", "sky", "shards", "light sky", "land", "copies"};
    private static final int STEP = 16_666_667;
    private final ClientGameTestContext game;
    private final TestInput input;
    private final TestSingleplayerContext world;
    private long frozen;
    private long most;

    SkyRun(ClientGameTestContext game, TestInput input, TestSingleplayerContext world) {
        this.game = game;
        this.input = input;
        this.world = world;
    }

    static void commands() {
        ClientCommandRegistrationCallback.EVENT.register((commands, registries) -> commands.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal("try").then(command("level")).then(command("shards"))));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> command(String name) {
        return LiteralArgumentBuilder.<FabricClientCommandSource>literal(name).then(RequiredArgumentBuilder.<FabricClientCommandSource, Integer>argument("number", IntegerArgumentType.integer(1)).executes(context -> {
            int number = IntegerArgumentType.getInteger(context, "number");
            if (name.equals("level")) Sky.level(number);
            else Sky.shards(number);
            return 1;
        }));
    }

    private static void say(String text) { Health.LOG.info("[play] {}", text); }

    private void check(String what, BooleanSupplier good) {
        if (!game.computeOnClient(mc -> good.getAsBoolean())) throw new AssertionError("Not true: " + what);
        say("good: " + what);
    }

    private void run(String... commands) {
        for (String command : commands) world.getServer().runCommand(command);
        game.waitTicks(20);
    }

    private void place(String where) {
        switch (where) {
            case "day" -> run("weather clear", "time set 6000", "fill -30 -61 20 30 -61 80 minecraft:grass_block", "tp @a 0 -59 -45 180 -12");
            case "snow" -> run("time set 3000", "tp @a 0 -59 8 0 -12");
            case "night" -> run("time set 18000", "tp @a 0 -59 8 0 -12");
            case "clouds" -> {
                game.runOnClient(mc -> mc.options.cloudStatus().set(CloudStatus.FANCY));
                run("weather clear", "time set 6000", "fill 60 -60 40 90 -20 44 minecraft:stone", "fill 70 -20 40 80 0 44 minecraft:stone", "fill 74 128 -41 76 128 -39 minecraft:glass", "tp @a 75 129 -40 0 -8", "fill 55 110 0 70 150 2 minecraft:white_concrete");
            }
            case "rain" -> run("time set 6000", "weather rain", "tp @a 0 -59 8 0 -12");
            case "indoors" -> run("weather clear", "time set 6000", "fill 40 -60 0 56 -52 16 minecraft:oak_planks hollow", "setblock 48 -59 10 minecraft:lantern", "tp @a 48 -59 4 0 -4");
            default -> throw new IllegalArgumentException(where);
        }
    }

    private void freeze() {
        game.runOnClient(mc -> {
            frozen = System.nanoTime();
            Stage.clock = () -> frozen;
        });
    }

    private void begin(String show) {
        game.runOnClient(mc -> moment(show));
        game.waitFor(mc -> Sky.playing(), 1200);
    }

    private void end() {
        game.runOnClient(mc -> frozen += 20_000_000_000L);
        game.waitFor(mc -> !Sky.playing(), 40);
    }

    private void shot(String name) { say("picture " + game.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix())); }

    private static void night(Path file) {
        try {
            var picture = javax.imageio.ImageIO.read(file.toFile());
            long light = 0;
            for (int x = 0; x < 60; x++) for (int y = 0; y < 20; y++) {
                int color = picture.getRGB(picture.getWidth() / 10 + x, 4 + y);
                light += (color >> 16 & 255) + (color >> 8 & 255) + (color & 255);
            }
            if (light / 3600 > 90) throw new AssertionError("Not true: night has fallen in " + file.getFileName() + ", the top is " + light / 3600);
        } catch (IOException missing) {
            throw new AssertionError(missing);
        }
    }

    void stills() {
        String[] wanted = System.getProperty("play.sky", "day:20:1.0+1.5+5.0,snow:shards:0.9+1.5+1.75+2.6,night:30:5.0,indoors:50:5.0").split(",");
        for (String each : wanted) {
            String[] parts = each.split(":");
            place(parts[0]);
            freeze();
            if (parts.length > 3) shot("sky-%s-before".formatted(parts[0]));
            begin(parts[1]);
            game.waitTicks(2);
            double at = 0;
            for (String moment : parts[2].split("\\+")) {
                double to = Double.parseDouble(moment);
                long ahead = Math.round((to - at) * 1e9);
                game.runOnClient(mc -> frozen += ahead);
                at = to;
                game.waitTicks(1);
                Path file = game.takeScreenshot(TestScreenshotOptions.of("sky-%s-%s-%s".formatted(parts[0], parts[1], moment)).disableCounterPrefix());
                say("picture " + file);
                if (at > .8 && at < 5.9 && !parts[1].equals("shards") || at > .8 && at < 3.3) night(file);
            }
            end();
        }
        game.runOnClient(mc -> Stage.clock = System::nanoTime);
        check("nothing broke", () -> !Sky.playing());
    }

    void screen() {
        Progress me = me();
        game.runOnClient(mc -> Progress.show(null));
        check("no Level tab without a level", () -> Progress.current() == null);
        place("snow");
        game.runOnClient(mc -> Progress.show(new Progress(null, 0, 0, 0, me.coins(), me.pay(), me.waiting(), null, me.look())));
        game.runOnClient(mc -> Stage.main().open(new odyssey.settings.SettingsView(() -> {})));
        game.waitTicks(20);
        shot("level-switched-off");
        game.runOnClient(mc -> Progress.show(me));
        game.waitFor(mc -> Sky.ready(), 400);
        game.runOnClient(mc -> Stage.main().open(new odyssey.map.MapView()));
        game.waitTicks(40);
        shot("level-map-before");
        game.runOnClient(mc -> Stage.main().open(LocalChat.level()));
        game.waitTicks(30);
        shot("level");
        Health.recheck();
        for (int level : new int[] {4, 14, 34, 44, 54}) {
            game.runOnClient(mc -> Progress.show(new Progress(level, me.xp(), me.from(), me.to(), me.coins(), me.pay(), me.waiting(), me.cards(), me.look())));
            game.waitTicks(12);
            shot("level-" + level);
        }
        measured("the Level screen open", 60, () -> {});
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(10);
        check("the screen closed", () -> !(Client.shown() instanceof StageScreen));
    }

    private static Progress me() { return Progress.of(said()); }

    private static odyssey.net.Model.Me said() {
        try {
            for (var frame : JsonParser.parseString(Files.readString(Path.of(System.getProperty("play.frames")))).getAsJsonObject().getAsJsonArray("server"))
                if (frame.getAsJsonObject().get("type").getAsString().equals("me")) return new com.google.gson.Gson().fromJson(frame, odyssey.net.Model.Me.class);
        } catch (IOException missing) {
            throw new AssertionError(missing);
        }
        throw new AssertionError("No example of me");
    }

    void first() {
        place("day");
        game.waitTicks(20);
        boolean aside = game.computeOnClient(mc -> SkyGpu.aside());
        boolean[] seen = {false, false};
        measured("the first moment ever", 200, () -> {
            if (Probe.CALLS[Probe.SKY] == 0) Sky.level(20);
            seen[0] |= Sky.playing();
            seen[1] |= Rewards.showing();
        });
        check(aside ? "it compiled beside the game and played" : "it showed a box instead of compiling", () -> seen[0] == aside && seen[1] != aside && Sky.ready() == aside);
        game.waitFor(mc -> !Sky.playing() && !Rewards.showing(), 400);
        game.runOnClient(mc -> Sky.level(20));
        game.waitFor(mc -> Sky.playing() || Rewards.showing(), 200);
        game.waitTicks(aside ? 80 : 20);
        check(aside ? "the sky is there in the picture" : "the box is there in the picture", () -> aside ? Sky.playing() : Rewards.showing());
        shot("first");
        check("it is remembered", SkyRun::remembered);
        unforced();
    }

    private static boolean remembered() { return Files.exists(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("." + odyssey.Brand.ID + "-cache").resolve("level")); }

    private void unforced() {
        check("nothing was forced", () -> !Sky.forced);
        if (game.computeOnClient(mc -> SkyGpu.aside())) {
            say("compiling beside the game held it up for %.2f ms at most".formatted(Probe.open / 1e6));
            check("no step of compiling held up the game for 4 ms", () -> Probe.open < 4_000_000);
        } else check("nothing was compiled or practised in the open game", () -> Probe.exposed == 0);
    }

    void real() {
        check("the last game left the mark of a level", SkyRun::remembered);
        check("nobody has told us a level yet", () -> Progress.current() == null);
        if (game.computeOnClient(mc -> SkyGpu.aside())) {
            game.waitFor(mc -> Sky.ready(), 1200);
            say("it compiled beside the game");
        } else check("it was compiled and drawn once behind the loading screen", () -> Sky.ready() && SkyCount.play$drawn() == SkyCount.play$compiled());
        unforced();
        place("day");
        game.runOnClient(mc -> odyssey.net.Model.accept(said()));
        check("nothing plays without news", () -> Progress.current() != null && !Sky.playing());
        boolean[] seen = {false, false};
        measured("a level, the way a player gets it", 220, () -> {
            if (!seen[0]) moment("20");
            seen[0] = true;
            seen[1] |= Sky.playing();
        });
        check("the sky played by itself", () -> seen[1]);
        longest("step of a level");
        game.waitFor(mc -> !Sky.playing(), 200);
        unforced();
    }

    void again() {
        for (int i = 2; i < 5; i++) {
            boolean[] seen = {false, false};
            measured("show number " + i, 160, () -> {
                if (!seen[0]) moment("20");
                seen[0] = true;
                seen[1] |= Sky.playing();
            });
            check("it played again", () -> seen[1]);
            game.waitFor(mc -> !Sky.playing(), 200);
        }
    }

    private void untouched(String when) {
        check("only the planets were prepared " + when, () -> SkyCount.play$compiled() <= 1 && SkyCount.play$drawn() <= 1 && !Sky.ready());
        check("and nothing of it in the open game " + when, () -> SkyGpu.aside() || Probe.exposed == 0);
        check("no mark of a level " + when, () -> !remembered());
    }

    void none() {
        untouched("on arrival");
        place("snow");
        untouched("after a while");
        game.runOnClient(mc -> odyssey.net.Model.accept(new odyssey.net.Model.Me(null, null, null, null, null, null, null, null, null)));
        game.runOnClient(mc -> Stage.main().open(new odyssey.settings.SettingsView(() -> {})));
        game.waitTicks(40);
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(10);
        untouched("for someone whose guild has no levels");
        game.runOnClient(mc -> odyssey.net.Model.accept(new odyssey.net.Model.Moment("event", null, "Boat race", null, "e1", java.time.Instant.now().plusSeconds(86_400).toString(), null, null)));
        game.waitFor(mc -> Rewards.showing(), 100);
        game.waitTicks(120);
        untouched("after an event was told");
        check("nothing was forced", () -> !Sky.forced);
    }

    private static void moment(String show) {
        boolean shards = show.equals("shards");
        odyssey.net.Model.accept(new odyssey.net.Model.Moment(shards ? "coins" : "level", shards ? null : Integer.valueOf(show), null, shards ? 20 : null, null, null, null, null));
    }

    void beside() {
        place("day");
        check("nothing of the sky was compiled", () -> !Sky.ready());
        game.runOnClient(mc -> moment("20"));
        game.waitTicks(20);
        check("a level is told without the sky", () -> !Sky.playing());
        shot("notice-vulkanmod");
        game.waitTicks(90);
        Progress me = me();
        game.runOnClient(mc -> Progress.show(me));
        game.runOnClient(mc -> Stage.main().open(LocalChat.level()));
        game.waitTicks(20);
        check("the simple look because of VulkanMod", () -> Health.reason().contains("VulkanMod"));
        shot("level-vulkanmod");
        game.runOnClient(mc -> Stage.main().open(new odyssey.map.MapView()));
        game.waitTicks(20);
        shot("map-vulkanmod");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(10);
        game.runOnClient(mc -> {
            var account = new odyssey.net.Model.Account("00000000-0000-0000-0000-000000000007", "Player", true, "WC1");
            odyssey.net.Model.accept(new odyssey.net.Model.Access("member", "7", List.of(account), true, null, null, null));
            odyssey.net.Model.accept(new odyssey.net.Model.People(true, List.of(new odyssey.net.Model.Person("7", "Tansy", List.of(account), null, 21, java.util.Map.of(), false)), List.of()));
        });
        input.pressKey(InputConstants.KEY_T);
        game.waitTick();
        input.typeChars("/" + odyssey.Brand.COMMAND + " home");
        input.pressKey(InputConstants.KEY_RETURN);
        game.waitFor(mc -> Client.shown() instanceof StageScreen, 60);
        game.waitTicks(20);
        shot("home-vulkanmod");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(10);
        check("still nothing was compiled", () -> !Sky.ready() && !Sky.playing());
    }

    void early() {
        place("day");
        Progress me = me();
        game.runOnClient(mc -> Progress.show(me));
        game.runOnClient(mc -> Stage.main().open(LocalChat.level()));
        game.waitTicks(20);
        check("nobody knew of a level before", () -> !Sky.ready() || SkyGpu.aside());
        check("all planets are there for a first level", () -> Stage.main().ui().bodies().size() == 7);
        shot("level-early");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(10);
    }

    private void rate(String what, int ticks) {
        long from = System.nanoTime();
        game.runOnClient(mc -> {
            Probe.reset();
            Probe.on = true;
        });
        game.waitTicks(ticks);
        int frames = game.computeOnClient(mc -> {
            Probe.on = false;
            return Probe.drawn();
        });
        say("%s: %.1f frames a second".formatted(what, frames / ((System.nanoTime() - from) / 1e9)));
    }

    void slow() {
        place("day");
        rate("with nothing playing", 30);
        game.runOnClient(mc -> moment("20"));
        game.waitFor(mc -> Sky.playing(), 1200);
        for (int i = 0; i < 6; i++) rate("show, second " + (i + 1), 20);
        check("it chose the light version by itself", Sky::isLight);
        game.waitFor(mc -> !Sky.playing(), 1200);
        for (String show : List.of("20", "50")) {
            freeze();
            begin(show);
            game.waitTicks(3);
            game.runOnClient(mc -> frozen += 5_000_000_000L);
            game.waitTicks(2);
            check("and stays with it", Sky::isLight);
            shot("sky-slow-" + show);
            end();
            game.runOnClient(mc -> Stage.clock = System::nanoTime);
        }
    }

    void reload() {
        place("day");
        check("the sky was ready on arrival, or compiles beside the game", () -> Sky.ready() || SkyGpu.aside());
        game.runOnClient(mc -> mc.reloadResourcePacks());
        game.waitFor(mc -> !Client.loading(), 1200);
        game.waitTicks(4);
        check("the sky is ready after a reload in the world", Sky::ready);
        unforced();
        Progress me = me();
        game.runOnClient(mc -> Progress.show(me));
        game.runOnClient(mc -> Stage.main().open(LocalChat.level()));
        game.waitTicks(30);
        shot("level-after-reload");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(10);
        game.runOnClient(mc -> moment("20"));
        game.waitFor(mc -> Sky.playing(), 1200);
        game.waitTicks(80);
        check("the sky is there in the picture", Sky::playing);
        shot("sky-after-reload");
        game.waitFor(mc -> !Sky.playing(), 200);
        unforced();
    }

    void rules() {
        check("the shaders were ready on arrival, or compile beside the game", () -> Sky.ready() || SkyGpu.aside());
        place("day");
        game.runOnClient(mc -> Stage.main().open(new odyssey.settings.SettingsView(() -> {})));
        game.runOnClient(mc -> {
            Sky.level(20);
            Sky.shards(20);
        });
        game.waitTicks(40);
        check("it waits while a screen is open", () -> !Sky.playing());
        run("gamemode survival @a", "damage @a[limit=1] 1");
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(10);
        check("it waits after a hit", () -> !Sky.playing());
        run("gamemode creative @a");
        game.waitFor(mc -> Sky.playing(), 160);
        say("it began after the fight");
        game.waitFor(mc -> !Sky.playing(), 400);
        game.waitFor(mc -> Sky.playing(), 40);
        say("the second came after the first");
        game.waitFor(mc -> !Sky.playing(), 400);
        game.runOnClient(mc -> Sky.level(21));
        game.waitTicks(20);
        shot("notice-level");
        game.waitTicks(90);
        game.runOnClient(mc -> odyssey.net.Model.accept(new odyssey.net.Model.Moment("event", null, "Boat race", null, "e1", java.time.Instant.now().plusSeconds(86_400).toString(), null, null)));
        game.waitTicks(20);
        shot("notice-event");
        game.waitTicks(90);
        game.runOnClient(mc -> odyssey.net.Model.accept(new odyssey.net.Model.Moment("gift", null, null, null, null, null, "7", "frame")));
        game.waitTicks(20);
        shot("notice-gift");
        game.waitTicks(90);
        game.runOnClient(mc -> odyssey.net.Model.accept(new odyssey.net.Model.Moment("card", null, "One cave", null, null, null, null, null)));
        game.waitTicks(20);
        shot("notice-card");
        game.waitTicks(90);
        game.runOnClient(mc -> Settings.SKY.set(false));
        game.runOnClient(mc -> Sky.shards(20));
        game.waitTicks(20);
        check("the off switch means a notice", () -> !Sky.playing());
        shot("notice-shards");
        game.runOnClient(mc -> Settings.SKY.set(true));
        game.waitTicks(90);
        game.runOnClient(mc -> {
            Settings.MOTION.set(false);
            Sky.level(50);
        });
        game.waitFor(mc -> Sky.playing(), 40);
        game.waitTicks(20);
        shot("reduced-level");
        game.waitFor(mc -> !Sky.playing(), 400);
        game.runOnClient(mc -> Sky.shards(20));
        game.waitFor(mc -> Sky.playing(), 40);
        game.waitTicks(20);
        shot("reduced-shards");
        game.runOnClient(mc -> Settings.MOTION.set(true));
        game.waitFor(mc -> !Sky.playing(), 400);
    }

    private void measured(String what, int ticks, Runnable each) {
        game.runOnClient(mc -> {
            Probe.reset();
            Probe.once = false;
            Probe.on = true;
        });
        for (int i = 0; i < ticks; i++) {
            game.runOnClient(mc -> each.run());
            game.waitTick();
        }
        game.runOnClient(mc -> Probe.on = false);
        most = Math.max(most, Probe.longest);
        say(what + ", beside it: " + Probe.compared());
        double n = Math.max(1, Probe.frames), sky = Math.max(1, Probe.CALLS[Probe.SKY]);
        say("%s: %d frames, our screen %.1f us each; sky %d calls, %.1f us and %.0f bytes each, slowest %.2f ms, on the processor %.2f ms, %d over 4 ms; %.1f us per frame of the show; the game's own part %.1f us and %.0f bytes per frame".formatted(what, Probe.frames, Probe.NANOS[Probe.OURS] / 1e3 / n, Probe.CALLS[Probe.SKY], Probe.NANOS[Probe.SKY] / 1e3 / sky, Probe.BYTES[Probe.SKY] / sky, Probe.longest / 1e6, Probe.longestWork / 1e6, Probe.late, Probe.NANOS[Probe.SKY] / 5e2 / Math.max(1, Probe.CALLS[Probe.SKY] - ticks), Probe.NANOS[Probe.GAME] / 5e2 / Math.max(1, Probe.CALLS[Probe.SKY] - ticks), 2.0 * Probe.BYTES[Probe.GAME] / Math.max(1, Probe.CALLS[Probe.SKY] - ticks)));
    }

    private void longest(String what) {
        say("longest %s %.2f ms".formatted(what, most / 1e6));
        check("no step took 4 ms", () -> most < 4_000_000);
    }

    private static long memory() {
        for (int i = 0; i < 3; i++) System.gc();
        return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
    }

    void measure() {
        place("day");
        long free = game.computeOnClient(mc -> memory());
        measured("before anything was asked for", 40, () -> {});
        Progress me = me();
        game.runOnClient(mc -> Progress.show(me));
        game.waitFor(mc -> Sky.ready(), 1200);
        game.runOnClient(mc -> Stage.main().open(LocalChat.level()));
        game.waitTicks(30);
        input.pressKey(InputConstants.KEY_ESCAPE);
        game.waitTicks(20);
        say("heap %.1f MB before, %.1f MB after the Level screen was opened and closed".formatted(free / 1048576.0, game.computeOnClient(mc -> memory()) / 1048576.0));
        say("compiling took %.1f ms in all, %.1f ms for the slowest".formatted(Probe.NANOS[Probe.COMPILE] / 1e6, Probe.slowestCompile / 1e6));
        for (boolean light : new boolean[] {false, true}) for (String show : List.of("20", "50", "shards")) {
            game.runOnClient(mc -> Sky.light(light));
            Arrays.fill(Stopwatch.SPENT, 0);
            Arrays.fill(Stopwatch.RUNS, 0);
            game.runOnClient(mc -> Sky.timing = true);
            begin(show);
            measured(show + (light ? " light" : ""), show.equals("shards") ? 80 : 130, () -> {});
            game.waitFor(mc -> !Sky.playing(), 200);
            if (!light) say("heap %.1f MB after %s".formatted(game.computeOnClient(mc -> memory()) / 1048576.0, show));
            StringBuilder out = new StringBuilder();
            double all = 0;
            for (int i = 0; i < NAMES.length; i++) if (Stopwatch.RUNS[i] > 0) {
                out.append(" %s %.3f,".formatted(NAMES[i], Stopwatch.SPENT[i] / 1e6 / Stopwatch.RUNS[i]));
                all += Stopwatch.SPENT[i] / 1e6 / Stopwatch.RUNS[i];
            }
            say("card, ms per pass, %s%s:%s all %.3f".formatted(show, light ? " light" : "", out, all));
        }
        say("compiling took %.1f ms in all, %.1f ms for the slowest".formatted(Probe.NANOS[Probe.COMPILE] / 1e6, Probe.slowestCompile / 1e6));
        measured("after it was over", 40, () -> {});
        say("heap %.1f MB before, %.1f MB after".formatted(free / 1048576.0, game.computeOnClient(mc -> memory()) / 1048576.0));
    }

    private static void moment(String kind, String id, String icon, String text, Integer coins, long by, long done, long goal, boolean guild) {
        boolean bar = kind.equals("progress");
        odyssey.net.Model.accept(new odyssey.net.Model.Moment(kind, null, text, coins, null, null, null, null, id, icon, bar ? by : null, bar ? done : null, bar ? goal : null, bar ? guild : null, null));
    }

    private void film(String name, int frames, java.util.function.IntConsumer each) {
        freeze();
        for (int i = 0; i < frames; i++) {
            int at = i;
            game.runOnClient(mc -> {
                frozen += STEP;
                mc.player.setYRot(mc.player.getYRot() + (float) Math.cos(at / 70.0) * .16f);
                each.accept(at);
            });
            if (i == frames / 2) check(name + " is visible", odyssey.game.Rewards::showing);
            Film.take(game);
        }
        game.runOnClient(mc -> Stage.clock = System::nanoTime);
        game.waitFor(mc -> !Rewards.showing(), 400);
    }

    void rewards() {
        String[] size = System.getProperty("play.size", "2560x1440").split("x");
        game.runOnClient(mc -> mc.options.guiScale().set(0));
        input.resizeWindow(Integer.parseInt(size[0]), Integer.parseInt(size[1]));
        Progress me = me();
        game.runOnClient(mc -> Progress.show(new Progress(4, me.xp(), me.from(), me.to(), me.coins(), me.pay(), me.waiting(), me.cards(), me.look())));
        place("day");
        game.waitTicks(200);
        film("comet", 92, at -> {
            if (at == 8) moment("progress", "d41", "raid", "Two guild raids", null, 1, 1, 2, false);
        });
        film("reward", 118, at -> {
            if (at != 8) return;
            moment("progress", "d41", "raid", "Two guild raids", null, 1, 2, 2, false);
            moment("progress", "e10", "guild", "A hundred boat races", null, 1, 79, 100, true);
            moment("card", "d41", null, "Two guild raids", 20, 0, 0, 0, false);
        });
        film("level", 84, at -> { if (at == 4) moment("19"); });
        game.waitTicks(200);
        freeze();
        begin("20");
        game.waitTick();
        for (int i = 0; i < 426; i++) {
            game.runOnClient(mc -> frozen += STEP);
            Film.take(game);
        }
        end();
        game.runOnClient(mc -> Stage.clock = System::nanoTime);
    }
}
