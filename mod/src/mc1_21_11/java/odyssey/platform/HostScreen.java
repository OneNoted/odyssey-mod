package odyssey.platform;

import net.minecraft.client.gui.GuiGraphics;
import odyssey.game.Stage;
import odyssey.game.StageScreen;

public final class HostScreen extends StageScreen {
    private final Canvas canvas = new Canvas();

    public HostScreen(Stage stage) { super(stage); }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) { stage.draw(canvas.on(graphics)); }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {}
}
