package odyssey.play.mixin;

import net.fabricmc.fabric.impl.client.gametest.TestInputImpl;
import net.minecraft.client.Minecraft;
import org.apache.commons.lang3.function.FailableConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = TestInputImpl.class, remap = false)
abstract class TestInputMixin {
    @ModifyArg(method = {"holdKey*", "releaseKey*", "typeChar", "typeChars", "scroll(DD)V", "setCursorPos", "moveCursor"},
        at = @At(value = "INVOKE", target = "Lnet/fabricmc/fabric/api/client/gametest/v1/context/ClientGameTestContext;runOnClient(Lorg/apache/commons/lang3/function/FailableConsumer;)V"),
        index = 0, require = 7)
    private FailableConsumer<Minecraft, RuntimeException> play$dispatch(FailableConsumer<Minecraft, RuntimeException> event) {
        return mc -> mc.execute(() -> event.accept(mc));
    }
}
