package odyssey.level;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import javax.imageio.ImageIO;

public final class Peaks {
    public static final int WIDE = 432, TALL = 192, SIDE = 144, HIGHEST = 96;
    static final int[] ACROSS = {77, 88, 98, 84, 93, 118}, HIGH = {30, 33, 34, 38, 55, 43};
    static final int FOOT = 26;

    private Peaks() {}

    public static ByteBuffer read(InputStream file) throws IOException {
        BufferedImage image = ImageIO.read(file);
        ByteBuffer out = ByteBuffer.allocateDirect(WIDE * TALL * 4).order(ByteOrder.nativeOrder());
        for (int color : image.getRGB(0, 0, WIDE, TALL, null, 0, WIDE)) out.put((byte) (color >> 16)).put((byte) (color >> 8)).put((byte) color).put((byte) -1);
        return out.flip();
    }

    static float scale(int tier, int across) {
        float scale = across / (float) ACROSS[tier];
        return scale < 1 ? scale : (float) Math.floor(scale + .15);
    }
}
