package odyssey.platform.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import odyssey.game.Chat;
import odyssey.game.ChatBar;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ClientPacketListener.class)
abstract class PacketMixin {
    @WrapMethod(method = "handleSystemChat", require = 0)
    private void odyssey$packet(ClientboundSystemChatPacket packet, Operation<Void> original) {
        if (Chat.reading() && !packet.overlay()) Chat.packet(packet.content());
        if (!packet.overlay()) Chat.feat(packet.content());
        original.call(packet);
    }

    @WrapMethod(method = {"sendChat", "sendCommand"}, require = 0)
    private void odyssey$guard(String text, Operation<Void> original) {
        if (!ChatBar.guard(text)) original.call(text);
    }
}
