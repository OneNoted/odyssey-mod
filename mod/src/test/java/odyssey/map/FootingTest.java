package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class FootingTest {
    private final Footing footing = new Footing();
    private Places places = row(0);

    private static Places row(int crowd) {
        int[] all = new int[(40 + crowd) * 3];
        for (int i = 0; i < 40 + crowd; i++) {
            all[i * 3] = i < 40 ? i * 40 : i % 5;
            all[i * 3 + 1] = 64;
            all[i * 3 + 2] = -1000 + (i < 40 ? 0 : i / 5 - 8);
        }
        return new Places(all);
    }

    private void wait(String world, double x, double y, int ticks) { for (int i = 0; i < ticks; i++) footing.step(world, places, x, y, -1000); }
    private void walk(String world, double from, double to, double y) { for (double x = from; x < to; x += .5) footing.step(world, places, x, y, -1000); }

    @Test
    void onlyANumberedWorldCounts() {
        for (String good : new String[] {"  Global [WC12]", "Global [NA3]", "Global [EU101] "}) assertFalse(Footing.numbered(good).isEmpty(), good);
        assertEquals("WC12", Footing.numbered("  Global [WC12]"));
        for (String bad : new String[] {null, "", "  Jay's Island", "Global", "Global []", "Global [Lobby]", "Global [WC]", "Global [WC12] Jay", "\n play.wynncraft.com \n", "[WC12]", "Global [12]"}) assertEquals("", Footing.numbered(bad), String.valueOf(bad));
    }

    @Test
    void landIsProvenByWalkingPastThreePlaces() {
        wait("WC1", 0, 64, Footing.SETTLE + 1);
        assertTrue(footing.settled());
        assertFalse(footing.proven(), "one place is not enough");
        walk("WC1", 0, 60, 64);
        assertFalse(footing.proven(), "two are not enough");
        walk("WC1", 60, 90, 64);
        assertTrue(footing.proven());
    }

    @Test
    void standingStillAmongManyPlacesProvesNothing() {
        places = row(20);
        wait("WC1", 0, 64, 2000);
        assertFalse(footing.proven());
    }

    @Test
    void aRoomOnTheSameSpotButAtAnotherHeightProvesNothing() {
        wait("WC1", 0, 20, Footing.SETTLE + 1);
        walk("WC1", 0, 1500, 20);
        assertFalse(footing.proven());
    }

    @Test
    void aJumpStartsOverAndSoDoesTheWayBack() {
        wait("WC1", 0, 64, Footing.SETTLE + 1);
        walk("WC1", 0, 90, 64);
        assertTrue(footing.proven());
        int before = footing.walk();
        wait("WC1", 800, 200, 1);
        assertNotEquals(before, footing.walk());
        assertFalse(footing.proven());
        int inside = footing.walk();
        wait("WC1", 90, 64, 1);
        assertNotEquals(inside, footing.walk());
        assertFalse(footing.proven());
        walk("WC1", 90, 200, 64);
        assertTrue(footing.proven());
    }

    @Test
    void fastMovementIsNotAJump() {
        wait("WC1", 0, 64, Footing.SETTLE + 1);
        int before = footing.walk();
        for (double x = 0; x < 1000; x += 20) footing.step("WC1", places, x, 64, -1000);
        assertEquals(before, footing.walk());
    }

    @Test
    void anotherWorldHousingOrAnUnknownListStartsOver() {
        for (String next : new String[] {"WC2", ""}) {
            wait("WC1", 0, 64, Footing.SETTLE + 1);
            walk("WC1", 0, 90, 64);
            assertTrue(footing.proven());
            int before = footing.walk();
            wait(next, 90, 64, 1);
            assertNotEquals(before, footing.walk());
            assertFalse(footing.settled());
            wait(next, 90, 64, Footing.SETTLE - 5);
            assertFalse(footing.settled(), "the first seconds never count");
        }
        wait("", 0, 64, 5000);
        walk("", 0, 1000, 64);
        assertFalse(footing.settled());
        assertFalse(footing.proven());
    }

    @Test
    void withoutTheListOfPlacesNothingIsProven() {
        for (double x = 0; x < 1500; x += .5) footing.step("WC1", null, x, 64, -1000);
        assertFalse(footing.proven());
    }

    @Test
    void aJumpRightBeforeTheThirdPlaceStartsOver() {
        wait("WC1", 0, 64, Footing.SETTLE + 1);
        walk("WC1", 0, 63, 64);
        assertFalse(footing.proven());
        wait("WC1", 600, 64, 1);
        walk("WC1", 600, 650, 64);
        assertFalse(footing.proven(), "two places before the jump and two after are not three");
        walk("WC1", 650, 690, 64);
        assertTrue(footing.proven());
    }

    @Test
    void aNameThatChangesWithinFiveSecondsNeverCounts() {
        for (int i = 0; i < 20; i++) {
            walk(i % 2 == 0 ? "WC1" : "WC2", i * 40, i * 40 + 40, 64);
            assertFalse(footing.settled());
            assertFalse(footing.proven());
        }
    }
}
