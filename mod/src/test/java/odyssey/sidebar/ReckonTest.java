package odyssey.sidebar;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;
import odyssey.lookup.Catalogue;
import odyssey.preview.Invented;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

final class ReckonTest {
    @ParameterizedTest
    @CsvSource(delimiter = '=', value = {"45*64+12 = 2892", "2+3*4 = 14", "(2+3)*4 = 20", "2 x 4 = 8", "2x4 = 8", "10/4 = 2.5", "1/3 = 0.3333", "7 - 10 = -3", "-(2+3)*2 = -10", "1,000*2 = 2000", "3k*2 = 6000", "1.5m/2 = 750000", "100 - 105 = -5", "45*64+ = 2880", "(45+3 = 48", "6×7 = 42", "84÷2 = 42", "3kx2 = 6000", "1.5mx(1+1) = 3000000", "12lex4 = 196608", "12le x4 = 196608", "3stxx2 = 6stx", "5ebx 3 = 960"})
    void itReckons(String text, String result) { assertEquals(result, Reckon.of(text).copy()); }

    @ParameterizedTest
    @CsvSource(delimiter = '=', value = {"835,904*1 = 835904", "1,000,000/2 = 500000", "1,500*2 = 3000", "1,500.5*2 = 3001", "12,500+1,5 = 12501.5", "1,5*2 = 3", "0,25*4 = 1", "0,250*4 = 1", "1,25+1 = 2.25", "1,2345*2 = 2.469", "1234,567*1 = 1234.567", "1,5le = 6144", "1.5le = 6144", "1,500e = 23eb 28e", "2,5k*2 = 5000"})
    void aCommaIsADecimalPointUnlessThreeDigitsFollow(String text, String result) { assertEquals(result, Reckon.of(text).copy()); }

    @Test
    void aResultIsAlsoInStacks() {
        assertEquals(List.of("2,892", "45 stacks and 12"), Reckon.of("45*64+12").lines());
        assertEquals(List.of("128", "2 stacks"), Reckon.of("2*64").lines());
        assertEquals(List.of("65", "1 stack and 1"), Reckon.of("64+1").lines());
        assertEquals(List.of("64"), Reckon.of("8*8").lines());
    }

    @Test
    void emeraldsAreSaidTheWayPlayersSayThem() {
        assertEquals(List.of("835,904 emeralds", "13,061 eb", "204 le 5 eb"), Reckon.of("3stx 12le 5eb").lines());
        assertEquals("835904", Reckon.of("3stx 12le 5eb").copy());
        assertEquals(List.of("3stx 12le 5eb", "835,904 emeralds", "13,061 eb", "204 le 5 eb"), Reckon.of("204le+5eb").lines());
        assertEquals(List.of("3stx 12le 5eb", "13,061 eb", "204 le 5 eb"), Reckon.of("835904e").lines());
        assertEquals("3stx 12le 5eb", Reckon.of("835,904 em").copy());
        assertEquals(List.of("100 emeralds"), Reckon.of("1eb 36e").lines());
        assertEquals(List.of("6,144 emeralds", "96 eb", "1 le 32 eb"), Reckon.of("1.5 le").lines());
        assertEquals(List.of("1 eb 36 e"), Reckon.of("100e").lines());
        assertEquals(List.of("12,288 emeralds", "192 eb", "3 le"), Reckon.of("12le/4").lines());
    }

    private static long pasted(String copied) { return Long.parseLong(copied.matches("-?\\d+") ? copied : Reckon.of(copied).copy()); }

    @Test
    void whatItCopiesIsTheSameNumberWhenItIsPastedBack() {
        Random random = new Random(199);
        int copied = 0;
        for (int i = 0; i < 20000; i++) {
            long value = random.nextLong(1L << 1 + random.nextInt(48)) * (random.nextBoolean() ? 1 : -1);
            Reckon one = Reckon.of(value + "e"), twice = Reckon.of(value + "e*2");
            assertEquals(value * 2, pasted(twice.copy()), twice.copy());
            if (one == null) continue;
            assertEquals(value, pasted(one.copy()), one.copy());
            copied++;
        }
        assertTrue(copied > 15000, copied + " amounts copied");
        assertEquals("-1eb 36e", Reckon.of("-100e").copy());
        assertEquals("-100", Reckon.of("-1eb 36e").copy());
    }

    @Test
    void anAmountOfEmeraldsStaysTogether() {
        assertEquals(Reckon.of("3le").lines().subList(0, 1), Reckon.of("1le 32eb*2").lines().subList(0, 1));
        assertEquals("3072", Reckon.of("1le 32eb/2").copy());
        assertEquals("6208", Reckon.of("1le 32eb + 1eb").copy());
        assertEquals("-28", Reckon.of("36e - 1eb").copy());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "bow", "Boots 60-65", "lvl 100-105", "100-105", "lvl>90", "level 90", "64", "64x", "-5", "-fire", "bow -fire", "a | b", "\"3le\"", "3 bows", "12lexx4", "3 exp", "3 ex", "2 boxes", "4 extra 2", "5e", "0e", "1,000,00*2", "1,5,5*2", "1, 2", "4/0", "9999999999*9999999999", "2(3)", "1 2", "le", "1..2", "3le 4", "* 3", "(", "()", "x", "#mana>5"})
    void aSearchStaysASearch(String text) { assertNull(Reckon.of(text), text); }

    @ParameterizedTest
    @ValueSource(strings = {"3s", "3st", "3 l", "3stx 1", "3stx 12", "3stx 12l", "3stx 12le 5", "1,5le 3"})
    void whileAnAmountIsTypedItIsBegun(String text) { assertTrue(Reckon.begun(text) && Reckon.of(text) == null, text); }

    @ParameterizedTest
    @ValueSource(strings = {"", "64", "3 bows", "bow", "3stx bow", "12 lances"})
    void aSearchIsNotBegun(String text) { assertFalse(Reckon.begun(text), text); }

    @Test
    void noNameIsTakenForASum() {
        Catalogue all = Invented.catalogue();
        for (int id = 0; id < all.size(); id++) assertNull(Reckon.of(all.name(id)), all.name(id));
    }
}
