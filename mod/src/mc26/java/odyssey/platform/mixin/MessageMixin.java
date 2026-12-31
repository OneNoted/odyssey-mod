package odyssey.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import odyssey.game.Chat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiMessage.class)
abstract class MessageMixin {
    @Shadow
    public abstract Component content();

    @WrapOperation(method = "splitLines", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"), require = 0)
    private List<FormattedCharSequence> odyssey$lines(FormattedText stored, int width, Font font, Operation<List<FormattedCharSequence>> wrap) {
        return Chat.lines(stored, width, font, text -> wrap.call(text, width, font));
    }

    @ModifyReturnValue(method = "tag", at = @At("RETURN"), require = 0)
    private GuiMessageTag odyssey$tag(GuiMessageTag tag) { return tag != null && Chat.flagged(content()) ? null : tag; }
}
