package odyssey.play;

import java.util.Collection;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class Previews {
    private static final Set<String> SHOWN = Set.of("Coordinates", "Territory", "Combat Experience");

    private Previews() {}

    public static void show() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("play", "previews"), graphics -> {
            try {
                Object manager = Class.forName("com.wynntils.core.components.Managers").getField("Overlay").get(null);
                for (Object overlay : (Collection<?>) manager.getClass().getMethod("getOverlays").invoke(manager)) {
                    if (!SHOWN.contains(overlay.getClass().getMethod("getTranslatedName").invoke(overlay))) continue;
                    for (var method : Class.forName("com.wynntils.core.consumers.overlays.Overlay").getMethods()) if (method.getName().equals("renderPreview")) method.invoke(overlay, graphics, Minecraft.getInstance().getWindow());
                }
            } catch (ReflectiveOperationException changed) {
                throw new IllegalStateException(changed);
            }
        });
    }
}
