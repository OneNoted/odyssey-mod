package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertNull;

import odyssey.preview.Letters;
import odyssey.preview.Preview;
import org.junit.jupiter.api.Test;

class LostTest {
    @Test void theOpenMapGoesOnWhenThePaintedLandIsLost() throws Exception {
        var ui = Preview.shot("map", Letters.own(), 1, 0xff4f7df3, 0xffc4d7ff).ui();
        ui.frame(2, 480, 270, 1, true, false);
        WorldMap.lost(new InternalError("disk full"));
        WorldMap.known().looked = 0;
        ui.reset();
        ui.frame(3, 480, 270, 1, true, false);
        assertNull(WorldMap.painted());
    }
}
