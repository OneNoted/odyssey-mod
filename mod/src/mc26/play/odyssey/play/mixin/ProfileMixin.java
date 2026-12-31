package odyssey.play.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.services.MinecraftServicesSessionService;
import com.mojang.authlib.services.ProfileResult;
import java.util.UUID;
import odyssey.game.Strangers;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = MinecraftServicesSessionService.class, remap = false)
abstract class ProfileMixin {
    @WrapMethod(method = "fetchProfile")
    private ProfileResult play$invented(UUID account, boolean secure, Operation<ProfileResult> real) {
        GameProfile profile = Strangers.profile(account);
        return profile == null ? null : new ProfileResult(profile);
    }
}
