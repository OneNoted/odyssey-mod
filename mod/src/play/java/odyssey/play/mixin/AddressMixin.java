package odyssey.play.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import odyssey.game.GuardRun;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class AddressMixin {
    @ModifyReturnValue(method = "getCurrentServer", at = @At("RETURN"))
    private ServerData play$address(ServerData actual) {
        var simulated = GuardRun.address;
        return simulated != null && actual == null && Minecraft.getInstance().getConnection() != null ? simulated : actual;
    }
}
