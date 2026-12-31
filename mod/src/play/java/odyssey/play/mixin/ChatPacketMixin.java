package odyssey.play.mixin;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import odyssey.game.ReleaseRun;
import odyssey.play.Run.ChatFault;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
abstract class ChatPacketMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V", at = @At("HEAD"))
    private void play$sent(Packet<?> packet, io.netty.channel.ChannelFutureListener listener, boolean flush, CallbackInfo info) {
        if (ChatFault.watching && packet instanceof net.minecraft.network.protocol.game.ServerboundChatPacket) ChatFault.packets++;
        if (packet instanceof ServerboundCustomClickActionPacket) ReleaseRun.clicks++;
    }
}
