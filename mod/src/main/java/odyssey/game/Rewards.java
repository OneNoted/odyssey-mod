package odyssey.game;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;
import odyssey.Brand;
import odyssey.hud.Box;
import odyssey.hud.Notices;
import odyssey.hud.Spot;
import odyssey.level.Corner;
import odyssey.level.Dots;
import odyssey.level.Fall;
import odyssey.level.Sign;
import odyssey.platform.Canvas;
import odyssey.platform.Client;
import odyssey.platform.SkyGpu;
import odyssey.platform.Stopwatch;
import odyssey.settings.Settings;

public final class Rewards {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final int ICON = 25, INK = 0x08091A;
    private static final int[][] EDGES = {{-1, 0}, {0, -1}, {1, 0}, {0, 1}, {1, 1}};
    private static final float LOOK = .2f;
    private static final Corner CORNER = new Corner(Brand.MAIN, Brand.ACCENT, Sounds::hear);
    private static final Dots UNDER = new Dots();
    private static final ByteBuffer NIGHT = ByteBuffer.allocateDirect(Fall.SIZE).order(ByteOrder.nativeOrder());
    private static long epoch;
    private static int fresh;
    private static float looked;
    private static int dot = 1;
    private static Box asked;
    private static Spot home, spot;

    private static final List<Runnable> WORDS = new ArrayList<>();
    private static final Corner.Letters LETTERS = Corner.letters(text -> MC.font.width(text), WORDS, Rewards::write);
    private static final Canvas CANVAS = new Canvas();

    private Rewards() {}

    static void start() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(Brand.ID, "night"), Canvas.hud(new Canvas(), Rewards::night));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Brand.ID, "rewards"), Canvas.hud(CANVAS, Rewards::draw));
        Notices.listen(Rewards::finished);
        Util.backgroundExecutor().execute(Rewards::rehearse);
    }

    private static void rehearse() {
        Corner tried = new Corner(Brand.MAIN, Brand.ACCENT, (sound, share) -> {});
        Dots dots = new Dots();
        ByteBuffer night = ByteBuffer.allocate(Fall.SIZE);
        Corner.Letters letters = Corner.letters(text -> text.length() * 6);
        for (int i = 0; i < 240; i++) {
            if (i % 60 == 0) tried.progress("" + i, "raid", "Rehearsal", 1, 2, 2);
            if (i % 60 == 0) tried.pop(null, Sign.SHARD, "Rehearsal", "", 20);
            tried.tick(i / 60f, true, true);
            tried.paint(dots.clear(), letters, i / 60f, 427, 240, new Spot(2, false, 424, 3, 1, true), true);
            tried.fall().write(night, 427, 240, 1, i / 60f, Brand.MAIN, Brand.ACCENT);
        }
    }

    static void progress(String id, String icon, String text, long by, long done, long goal) {
        CORNER.progress(id, icon, text, by, done, goal);
    }

    static void card(String id, String text, int coins) { CORNER.card(id, text, coins, Settings.POPUPS.get()); }
    static void pop(Sign sign, String text, String when, int coins) { if (Settings.POPUPS.get()) CORNER.pop(null, sign, text, when, coins); }
    public static void finished(String list) { pop(Sign.TICK, list, "Complete", 0); }
    public static void clear() { CORNER.clear(); }
    public static boolean showing() { return CORNER.showing(); }

    static List<Box> under() { return !CORNER.showing() || spot == null || epoch == 0 ? List.of() : List.of(new Spot(spot.across(), spot.up(), spot.x() * dot, spot.y() * dot, dot, true).holds(asked)); }

    private static void write(String text, int x, int y, int scale, int color, float seen) {
        int alpha = Math.round(255 * seen);
        if (alpha < 8) return;
        Component word = Component.literal(text);
        for (int[] at : EDGES) CANVAS.text(word, (x + at[0] * (at[0] == at[1] ? scale : 1)) * dot, (y + at[1] * (at[0] == at[1] ? scale : 1)) * dot, scale * dot, alpha << 24 | INK);
        CANVAS.text(word, x * dot, y * dot, scale * dot, alpha << 24 | color & 0xFFFFFF);
    }

    private static void night(Canvas canvas) {
        if (fresh <= 0 || CORNER.fall().isEmpty()) return;
        canvas.begin(MC.getWindow().getGuiScale());
        canvas.night();
        canvas.end();
    }

    static void frame() {
        if (fresh <= 0 || --fresh < 0 || CORNER.fall().isEmpty()) return;
        int wide = MC.getWindow().getWidth(), tall = MC.getWindow().getHeight();
        float now = (Stage.clock.getAsLong() - epoch) * 1e-9f;
        if (!Sky.playing()) Sky.weigh(now);
        CORNER.fall().step(Sky.isLight() ? 8 : 4);
        CORNER.fall().write(NIGHT, wide, tall, dot, now, Brand.MAIN, Brand.ACCENT);
        SkyGpu.fall(NIGHT, CORNER.fall().area(wide, tall), wide, tall, dot, CORNER.fall().step());
    }

    private static void draw(Canvas canvas) {
        if (CORNER.isEmpty()) {
            if (epoch != 0) {
                SkyGpu.closeFall();
                if (!Sky.playing()) Stopwatch.close();
            }
            epoch = 0;
            fresh = 0;
            return;
        }
        if (MC.player == null) return;
        long clock = Stage.clock.getAsLong();
        if (epoch == 0) {
            epoch = clock;
            looked = -1;
            Sky.fresh();
        }
        float now = (clock - epoch) * 1e-9f;
        int wide = MC.getWindow().getWidth(), tall = MC.getWindow().getHeight();
        Spot chosen = Overhead.hud().rewards(wide, tall, MC.getWindow().getGuiScale());
        CORNER.ways(!Settings.MOTION.get(), !Settings.COMET.get(), MC.options.highContrast().get(), Integer.parseInt(Settings.HUD_NOTICES.get().split(" ")[0]));
        CORNER.tick(now, (Client.shown() == null || Client.shown() instanceof ChatScreen) && !Client.loading() && !Sky.playing(), chosen.shown());
        if (!CORNER.showing() && CORNER.fall().isEmpty()) return;
        fresh = 2;
        dot = chosen.dot();
        Box room = CORNER.room(LETTERS);
        if (looked < 0 || now - looked > LOOK || !room.equals(asked) || !chosen.equals(home)) {
            looked = now;
            asked = room;
            home = chosen;
            Spot free = Corner.place(taken(wide), chosen, wide, tall, room);
            spot = new Spot(free.across(), free.up(), Math.floorDiv(free.x(), dot), Math.floorDiv(free.y(), dot), 1, true);
        }
        WORDS.clear();
        CORNER.paint(UNDER.clear(), LETTERS, now, wide / dot, tall / dot, spot, Sky.falls());
        canvas.begin(MC.getWindow().getGuiScale());
        canvas.dots(UNDER, dot);
        WORDS.forEach(Runnable::run);
        canvas.end();
    }

    private static List<Box> taken(int wide) {
        List<Box> out = new ArrayList<>(Overhead.around());
        int good = 0, bad = 0, scale = MC.getWindow().getGuiScale();
        for (MobEffectInstance effect : MC.player.getActiveEffects()) if (effect.showIcon()) {
            if (effect.getEffect().value().isBeneficial()) good++;
            else bad++;
        }
        if (good > 0) out.add(new Box(wide - good * ICON * scale, 0, good * ICON * scale, (ICON + 1) * scale));
        if (bad > 0) out.add(new Box(wide - bad * ICON * scale, 0, bad * ICON * scale, (2 * ICON + 2) * scale));
        Sequoia.popups(out);
        return out;
    }
}
