package odyssey.platform.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import odyssey.game.Sidebar;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EffectsInInventory.class)
abstract class EffectsMixin {
    @WrapMethod(method = "extractRenderState", require = 0)
    private void odyssey$aside(GuiGraphicsExtractor graphics, Operation<Void> original) { if (!Sidebar.covers()) original.call(graphics); }
}
