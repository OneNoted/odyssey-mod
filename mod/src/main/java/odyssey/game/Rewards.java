package odyssey.game;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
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
import odyssey.level.Progress;
import odyssey.level.Show;
import odyssey.level.Sign;
import odyssey.platform.Canvas;
import odyssey.platform.Client;
import odyssey.settings.Settings;

public final class Rewards {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final int ICON = 25;
    private static final float LOOK = .2f;
    private static final Corner CORNER = new Corner(Brand.MAIN, Brand.ACCENT, Rewards::hear);
    private static final Dots UNDER = new Dots(), OVER = new Dots();
    private static long epoch;
    private static float looked;
    private static int dot = 1;
    private static Box asked;
    private static Spot home, spot;

    private static final List<Runnable> WORDS = new ArrayList<>();
    private static final Corner.Letters LETTERS = Corner.letters(text -> MC.font.width(text), WORDS, Rewards::write);
    private static final Canvas CANVAS = new Canvas();

    private Rewards() {}

    private static void hear(Sign pop, double share, boolean done) {
        if (pop == null) Sounds.hit(share, done);
        else Sounds.pop();
    }

    static void start() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Brand.ID, "rewards"), Canvas.hud(CANVAS, Rewards::draw));
        Notices.listen(Rewards::finished);
        Util.backgroundExecutor().execute(Rewards::rehearse);
    }

    private static void rehearse() {
        Corner tried = new Corner(Brand.MAIN, Brand.ACCENT, (pop, share, done) -> {});
        Dots under = new Dots(), over = new Dots();
        Corner.Letters letters = Corner.letters(text -> text.length() * 6);
        for (int i = 0; i < 240; i++) {
            if (i % 60 == 0) tried.progress("" + i, "raid", "Rehearsal", 1, 1, 2);
            tried.tick(i / 60f, true, true);
            tried.paint(under.clear(), over.clear(), letters, i / 60f, 427, 240, new Spot(2, false, 424, 3, 1, true), i / 60);
        }
    }

    static void progress(String id, String icon, String text, long by, long done, long goal) {
        if (Settings.COMET.get()) CORNER.progress(id, icon, text, by, done, goal);
    }

    static void card(String id, String text, int coins) { CORNER.card(id, text, coins, Settings.POPUPS.get()); }
    static void pop(Sign sign, String text, String when, int coins) { if (Settings.POPUPS.get()) CORNER.pop(null, sign, text, when, coins); }
    public static void finished(String list) { pop(Sign.TICK, list, "Complete", 0); }
    public static void clear() { CORNER.clear(); }
    public static boolean showing() { return CORNER.showing(); }

    private static void write(String text, int x, int y, int color, float seen) {
        if (seen > .05f) CANVAS.text(Component.literal(text), x * dot, y * dot, dot, Math.round(255 * seen) << 24 | color & 0xFFFFFF);
    }

    private static void draw(Canvas canvas) {
        if (CORNER.isEmpty()) {
            epoch = 0;
            return;
        }
        if (MC.player == null) return;
        long clock = Stage.clock.getAsLong();
        if (epoch == 0) {
            epoch = clock;
            looked = -1;
        }
        float now = (clock - epoch) * 1e-9f;
        int wide = MC.getWindow().getWidth(), tall = MC.getWindow().getHeight();
        Spot chosen = Overhead.hud().rewards(wide, tall, MC.getWindow().getGuiScale());
        CORNER.ways(!Settings.MOTION.get(), Integer.parseInt(Settings.HUD_NOTICES.get().split(" ")[0]));
        CORNER.tick(now, (Client.shown() == null || Client.shown() instanceof ChatScreen) && !Client.loading() && !Sky.playing(), chosen.shown());
        if (!CORNER.showing()) return;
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
        CORNER.paint(UNDER.clear(), OVER.clear(), LETTERS, now, wide / dot, tall / dot, spot, Progress.current() == null || Progress.current().level() == null ? 0 : Show.tier(Progress.current().level()));
        canvas.begin(MC.getWindow().getGuiScale());
        canvas.dots(UNDER, dot);
        WORDS.forEach(Runnable::run);
        canvas.dots(OVER, dot);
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
