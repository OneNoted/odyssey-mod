package odyssey.sidebar;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class AmountTest {
    @Test
    void aNumberAndAnXBeforeAName() {
        assertEquals(new Amount(64, "boots 60-65", 3, 4), Amount.of("64x boots 60-65"));
        assertEquals(new Amount(8, "bow", 4, 6), Amount.of(" 8 x  bow"));
        assertEquals(new Amount(12, "", 3, 3), Amount.of("12×"));
        assertEquals(new Amount(12, "", 3, 4), Amount.of("12x "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "64", "64 boots 60-65", "60 boots 60-65", "0x boots", "x boots", "5 xylo", "64xboots", "boots 64x", "12345x bow", "99999x boots", "-3x bow"})
    void anythingElseIsASearch(String text) { assertNull(Amount.of(text)); }
}
