package odyssey.platform;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;

public interface Container {
    final class Front {
        private static final Canvas CANVAS = new Canvas();
        private static Object screen;
        private static Consumer<Canvas> draw;

        private Front() {}

        static void set(Object on, Consumer<Canvas> how) {
            screen = on;
            draw = how;
        }
    }

    Slot odyssey$hovered();

    int odyssey$left();

    int odyssey$top();

    int odyssey$wide();

    int odyssey$tall();

    static void front(Object screen, GuiGraphics graphics) {
        if (Front.draw == null || Front.screen != screen) return;
        graphics.nextStratum();
        Front.draw.accept(Front.CANVAS.on(graphics));
    }
}
