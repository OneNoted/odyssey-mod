package odyssey.game;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import odyssey.level.Show;

final class Rays {
    private static final double FAR = 192;

    private Rays() {}

    static boolean open(Show show) {
        Minecraft game = Minecraft.getInstance();
        LocalPlayer player = game.player;
        int width = game.getWindow().getWidth(), height = game.getWindow().getHeight(), free = 0;
        double zoom = Math.tan(Math.toRadians(game.options.fov().get() / 2.0)) / (height / 2.0), spread = show.dot() * 30;
        Vec3 ahead = Vec3.directionFromRotation(player.getXRot(), player.getYRot()), up = Vec3.directionFromRotation(player.getXRot() - 90, player.getYRot()), right = ahead.cross(up);
        for (int i = 0; i < 9; i++) {
            double across = show.x(0, 1) + (i % 3 - 1) * spread - width / 2.0, down = Math.max(1, show.y(0, 1) + (i / 3 - 1) * spread) - height / 2.0;
            if (free(player, ahead.add(right.scale(across * zoom)).add(up.scale(-down * zoom)).normalize())) free++;
        }
        return free >= 5;
    }

    private static boolean free(LocalPlayer player, Vec3 way) {
        Vec3 from = player.getEyePosition(), to = from.add(way.scale(FAR));
        for (int i = 0; i < 16; i++) {
            BlockHitResult hit = player.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.MISS) return true;
            if (player.level().getBlockState(hit.getBlockPos()).getRenderShape() != RenderShape.INVISIBLE) return false;
            from = hit.getLocation().add(way);
        }
        return true;
    }
}
