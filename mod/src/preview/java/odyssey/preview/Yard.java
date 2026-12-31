package odyssey.preview;

import java.util.List;
import odyssey.hud.Box;
import odyssey.hud.HudView;
import odyssey.hud.Other;

public final class Yard implements HudView.Outside {
    public List<Box> taken = List.of();
    public List<Other> others = List.of();
    public int scale = 2, asked;
    public String about = "";

    @Override
    public List<Box> taken() {
        asked++;
        return taken;
    }

    @Override
    public int scale() { return scale; }

    @Override
    public List<Other> others() { return others; }

    @Override
    public void settings(String about) { this.about = about; }

    @Override
    public void done() {}
}
