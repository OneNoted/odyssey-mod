package odyssey.play.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.io.InputStream;
import odyssey.game.Strangers;
import odyssey.shop.Portraits;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = Portraits.class, remap = false)
abstract class PortraitsMixin {
    @WrapMethod(method = "download")
    private InputStream play$invented(String skin, Operation<InputStream> real) { return Strangers.open(skin); }
}
