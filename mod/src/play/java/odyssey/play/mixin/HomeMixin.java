package odyssey.play.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import odyssey.play.HomeRun;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "odyssey.game.Home", remap = false)
abstract class HomeMixin {
    @WrapMethod(method = "start")
    private static void play$start(Operation<Void> original) {
        long from = System.nanoTime();
        original.call();
        HomeRun.started = System.nanoTime() - from;
    }
}
