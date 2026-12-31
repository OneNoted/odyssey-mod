package odyssey.game;

import net.fabricmc.loader.api.FabricLoader;

final class Others {
    private Others() {}

    static boolean shaders() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return false;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            return (boolean) api.getMethod("isShaderPackInUse").invoke(api.getMethod("getInstance").invoke(null));
        } catch (ReflectiveOperationException | LinkageError changed) {
            return true;
        }
    }
}
