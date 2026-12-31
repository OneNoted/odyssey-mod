package odyssey;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import odyssey.preview.Gl;
import odyssey.preview.Preview;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class GoldenTest {
    @ParameterizedTest
    @CsvSource({
        "settings,2,true",
        "settings-big,1,false",
        "settings-menu,2,false",
        "settings-contrast,2,true",
        "lookup,2,false",
        "lookup-big,1,false",
        "lookup-map,2,false",
        "lookup-large,2,true",
        "sidebar,2,false",
        "sidebar-sum,2,false",
        "sidebar-bookmarks,2,false",
        "parts,2,false",
        "map,2,true",
        "map-near-big,1,false",
        "map-list,2,false",
        "map-near,2,false",
        "level,2,false",
        "level-big,1,true",
        "level-next,2,false",
        "level-early,2,false",
        "quests,2,false",
        "quests-big,1,true",
        "quests-weekly,2,false",
        "quests-swap,2,true",
        "quests-old,3,false",
        "quests-none,2,false",
        "marks,2,false",
        "things,2,false",
        "hud,2,true",
        "hud-arrange,2,false",
        "hud-quest,2,true",
        "home,2,false",
        "home-big,1,true",
        "home-person,2,true",
        "home-unlinked,2,true",
        "shop,2,true",
        "shop-sure,3,false",
        "shop-refused-wide,2,false",
        "shop-more,2,false",
        "picture,2,true",
        "picture-failed,2,false"})
    void everyScreenLooksAsApproved(String name, int scale, boolean bright) throws IOException {
        Preview.Shot shot = Preview.shot(name, Screen.letters(), scale, Screen.MAIN, Screen.ACCENT);
        int w = shot.width(), h = shot.height();
        ByteBuffer pixels = Screen.gl().draw(shot.ui(), w, h, bright);
        String file = "%s-%s-%d.png".formatted(name, bright ? "bright" : "dark", scale);
        Path golden = Path.of(System.getProperty("goldens"), file), fresh = Files.createDirectories(Path.of("build/goldens")).resolve(file);
        Gl.png(fresh, pixels, w, h);
        assertTrue(Files.exists(golden), "No approved picture. Look at " + fresh.toAbsolutePath() + " and copy it to " + golden);
        BufferedImage wanted = ImageIO.read(golden.toFile());
        assertTrue(wanted.getWidth() == w && wanted.getHeight() == h, "The size changed");
        int wrong = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int color = wanted.getRGB(x, y), at = ((h - 1 - y) * w + x) * 4, far = 0;
                for (int c = 0; c < 3; c++) far = Math.max(far, Math.abs((color >> 16 - c * 8 & 255) - (pixels.get(at + c) & 255)));
                if (far > 3) wrong++;
            }
        }
        assertTrue(wrong * 2000L < (long) w * h, wrong + " pixels differ. Compare " + fresh.toAbsolutePath() + " with " + golden);
    }
}
