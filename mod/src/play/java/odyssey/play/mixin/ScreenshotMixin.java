package odyssey.play.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import java.nio.file.Path;
import java.util.function.Function;
import net.fabricmc.fabric.impl.client.gametest.context.ClientGameTestContextImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = ClientGameTestContextImpl.class, remap = false)
abstract class ScreenshotMixin {
    @ModifyArg(method = "takeScreenshot", at = @At(value = "INVOKE",
        target = "Lnet/fabricmc/fabric/impl/client/gametest/context/ClientGameTestContextImpl;doTakeScreenshot(Lnet/fabricmc/fabric/impl/client/gametest/screenshot/TestScreenshotCommonOptionsImpl;Ljava/util/function/Function;)Ljava/lang/Object;"),
        index = 1, require = 1)
    private Function<NativeImage, Path> play$release(Function<NativeImage, Path> save) {
        return image -> {
            try (image) {
                return save.apply(image);
            }
        };
    }
}
