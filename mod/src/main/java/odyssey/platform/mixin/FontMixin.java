package odyssey.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;
import odyssey.game.Emoji;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Font.class)
abstract class FontMixin {
    @ModifyReturnValue(method = "getGlyph", at = @At("RETURN"), require = 0)
    private BakedGlyph odyssey$emoji(BakedGlyph original, int code, Style style) {
        return code == '■' && style.getClickEvent() != null ? Emoji.glyph(original, style) : original;
    }
}
