package odyssey.platform.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import odyssey.game.ChatBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatScreen.class)
abstract class ChatScreenMixin {
    @Shadow protected EditBox input;
    @Unique private final ChatBar odyssey$bar = new ChatBar();

    @Inject(method = "init", at = @At("RETURN"), require = 0)
    private void odyssey$opened(CallbackInfo info) { ChatBar.opened(input); }

    @Inject(method = "onEdited", at = @At("RETURN"), require = 0)
    private void odyssey$edit(String text, CallbackInfo info) { odyssey$bar.edit(text); }

    @WrapMethod(method = "handleComponentClicked", require = 0)
    private boolean odyssey$picture(net.minecraft.network.chat.Style style, boolean insert, Operation<Boolean> original) {
        return odyssey.game.Chat.link(style) || odyssey.game.Pictures.click(style) || original.call(style, insert);
    }

    @Inject(method = "removed", at = @At("HEAD"), require = 0)
    private void odyssey$clear(CallbackInfo info) { ChatBar.removed(); }

    @WrapMethod(method = "handleChatInput", require = 0)
    private void odyssey$input(String text, boolean remember, Operation<Void> original) {
        if (!ChatBar.intercept(text)) original.call(text, remember);
    }

    @WrapMethod(method = "keyPressed", require = 0)
    private boolean odyssey$key(KeyEvent key, Operation<Boolean> original) {
        return odyssey$bar.key(input, key.key()) || original.call(key);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0), require = 0)
    private void odyssey$box(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color, Operation<Void> original) {
        odyssey$bar.bounds(left, top, right);
        original.call(graphics, left, top, right, bottom, color);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void odyssey$paint(GuiGraphicsExtractor graphics, CallbackInfo info) {
        odyssey$bar.canvas.on(graphics);
        odyssey$bar.draw(input);
    }
}
