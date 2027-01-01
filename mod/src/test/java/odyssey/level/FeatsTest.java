package odyssey.level;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FeatsTest {
    private static final long SECOND = 1_000_000_000L;
    private static final String MARK = "\udaff\udffc\ue001\udb00\udc06 ";
    private final Feats feats = new Feats();

    private String chat(String text, long at) { return feats.chat(text, "", "Pip_7", at * SECOND); }

    @Test void aGuildRaidCountsOnlyForThoseWhoFinishedIt() {
        String rest = ", and Wren finished The Nameless Anomaly and claimed 2x Aspects,\n" + MARK + "2048x Emeralds, and +10367m Guild Experience, and +410 Seasonal Rating";
        assertEquals("raid", chat(MARK + "AAA, Pip_7" + rest, 0));
        assertNull(chat(MARK + "AAA, Pip_77" + rest, 0));
        assertNull(chat("Brannoc: Pip_7 finished dinner", 0));
        assertEquals("raid", feats.chat(MARK + "Nick, CCC" + rest, "Pip_7 ", "Pip_7", 0));
    }

    @Test void aWarCountsOnceAndOnlyWithItsTowerInSight() {
        String taken = "Territory Captured!\nCaptured \"Amber Hill\" and +410 Seasonal Rating";
        assertNull(chat(taken, 0));
        feats.boss("[WREN] Amber Hill Tower - \u2764 300000 (25%) - \u2620 1200-1800 (2.5x)", 10 * SECOND);
        assertEquals("war", chat(taken, 30));
        assertNull(chat(taken, 31));
        feats.boss("Amber Hill Tower", 40 * SECOND);
        assertNull(chat(taken, 41));
        feats.boss("[WREN] Amber Hill Tower - \u2764 300000 (25%) - \u2620 1200-1800 (2.5x)", 50 * SECOND);
        assertNull(chat(taken, 150));
    }

    @Test void eventsAndLootrunsAreReadWithTheirCodes() {
        assertEquals("world", chat("\u00a7#00bdbfff\ue001 \u00a7fEvent Completed", 0));
        assertNull(chat("\u00a7#00bdbfff\ue001 \u00a7fEvent Failed", 0));
        assertEquals("lootrun", chat("\udb00\udc62\u00a76\u00a7lLootrun Completed!", 0));
        assertNull(chat("Wren: Event Completed", 0));
    }
}
