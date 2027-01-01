package odyssey.platform.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import odyssey.game.Sidebar;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EffectsInInventory.class)
abstract class EffectsMixin {
    @WrapMethod(method = "render", require = 0)
    private void odyssey$aside(GuiGraphics graphics, int x, int y, Operation<Void> original) { if (!Sidebar.covers()) original.call(graphics, x, y); }
}
