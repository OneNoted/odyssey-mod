package odyssey.game;

import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.FireworkExplosion.Shape;
import net.minecraft.world.phys.Vec3;
import odyssey.Brand;
import odyssey.net.Model;
import odyssey.platform.Client;
import odyssey.settings.Settings;

final class Fireworks {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final int SHOTS = 13, EACH = 9, AWAY = 12, SIDE = 7, HIGH = 5;
    private static final int[] COLORS = {Brand.MAIN & 0xFFFFFF, Brand.ACCENT & 0xFFFFFF, 0x9270EE, 0xFFFFFF};
    private static final Shape[] SHAPES = {Shape.LARGE_BALL, Shape.STAR, Shape.BURST};
    private static final RandomSource DICE = RandomSource.create();
    private static UUID who;
    private static int left, wait;

    private Fireworks() {}

    static void start() { ClientTickEvents.END_CLIENT_TICK.register(client -> tick()); }

    static void party() { begin(MC.player); }

    static void cheer(String person) {
        Model.Person friend = Model.current().people().get(person);
        if (friend == null || MC.level == null) return;
        for (Model.Account account : friend.accounts()) begin(MC.level.getPlayerByUUID(UUID.fromString(account.uuid())));
    }

    private static void begin(Player player) {
        if (player == null || !Settings.SKY.get() || !Settings.MOTION.get()) return;
        who = player.getUUID();
        left = SHOTS;
        wait = 0;
    }

    private static void tick() {
        if (left == 0 || --wait > 0) return;
        Player player = MC.level == null ? null : MC.level.getPlayerByUUID(who);
        if (player == null) {
            left = 0;
            return;
        }
        wait = EACH;
        left--;
        double side = (left % 2 == 0 ? 1 : -1) * (SIDE * .4 + DICE.nextDouble() * SIDE), turn = Math.toRadians(player.getYRot());
        double free = player == MC.player ? Math.max(2, player.pick(AWAY, 1, false).getLocation().distanceTo(player.getEyePosition()) - 1) : 0;
        Vec3 at = player.position().add(-Math.sin(turn) * free, 0, Math.cos(turn) * free).add(Math.cos(turn) * side, HIGH * (.6 + DICE.nextDouble()), Math.sin(turn) * side);
        Client.firework(at.x, at.y, at.z, List.of(new FireworkExplosion(SHAPES[left % SHAPES.length], IntList.of(COLORS[left % COLORS.length], COLORS[(left + 1) % COLORS.length]), IntList.of(0xFFFFFF), left % 2 == 0, true)));
    }
}
