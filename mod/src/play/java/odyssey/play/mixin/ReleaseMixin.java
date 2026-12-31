package odyssey.play.mixin;

import java.net.URI;
import java.net.http.HttpRequest;
import odyssey.game.ReleaseRun;
import odyssey.net.Update;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = Update.class, remap = false)
abstract class ReleaseMixin {
    @ModifyArg(method = "get", at = @At(value = "INVOKE", target = "Ljava/net/http/HttpClient;send(Ljava/net/http/HttpRequest;Ljava/net/http/HttpResponse$BodyHandler;)Ljava/net/http/HttpResponse;"), index = 0)
    private HttpRequest play$loopback(HttpRequest request) {
        return HttpRequest.newBuilder(request, (key, value) -> true)
            .uri(URI.create("http://127.0.0.1:" + ReleaseRun.port + request.uri().getPath())).build();
    }
}
