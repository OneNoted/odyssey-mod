package odyssey.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.network.chat.TextColor;
import odyssey.game.NameColors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.gui.Font$PreparedTextBuilder")
abstract class NameMixin {
    @ModifyReturnValue(method = "getTextColor", at = @At("RETURN"), require = 0)
    private int odyssey$name(int original, TextColor ink) {
        return ink == null ? original : NameColors.draw(original, ink);
    }
}
