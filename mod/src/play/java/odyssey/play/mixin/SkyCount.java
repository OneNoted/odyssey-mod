package odyssey.play.mixin;

import odyssey.game.Sky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = Sky.class, remap = false)
public interface SkyCount {
    @Accessor("compiled")
    static int play$compiled() { throw new AssertionError(); }

    @Accessor("drawn")
    static int play$drawn() { throw new AssertionError(); }
}
