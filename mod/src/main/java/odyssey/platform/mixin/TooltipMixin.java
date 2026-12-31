package odyssey.platform.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import odyssey.platform.Tight;
import org.joml.Vector2ic;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(DefaultTooltipPositioner.class)
abstract class TooltipMixin {
    @WrapMethod(method = "positionTooltip(IIIIII)Lorg/joml/Vector2ic;", require = 0)
    private Vector2ic odyssey$fit(int wide, int high, int x, int y, int w, int h, Operation<Vector2ic> original) {
        Vector2ic ours = Tight.place(wide, high, x, y, w, h);
        return ours == null ? original.call(wide, high, x, y, w, h) : ours;
    }
}
