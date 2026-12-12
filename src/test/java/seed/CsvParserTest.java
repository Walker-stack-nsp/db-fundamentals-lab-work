package seed;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CsvParserTest {

    private static final String SAMPLE = "id,note\r\n"
            + "1,\"Excellent progress, ahead of the class.\"\r\n"
            + "2,\"She said \"\"well done\"\"\"\r\n";

    @Test
    void keepsCommasInsideQuotedFields() {
        List<List<String>> records = CsvParser.parse(SAMPLE);

        assertEquals(List.of("1", "Excellent progress, ahead of the class."), records.get(1));
    }

    @Test
    void turnsDoubledQuotesIntoOneQuote() {
        List<List<String>> records = CsvParser.parse(SAMPLE);

        assertEquals(List.of("2", "She said \"well done\""), records.get(2));
    }

    @Test
    void givesTheSameResultEveryTimeBecauseNoStateIsShared() {
        assertEquals(CsvParser.parse(SAMPLE), CsvParser.parse(SAMPLE));
    }

    @Test
    void rejectsAnUnterminatedQuotedField() {
        assertThrows(SeedDataException.class, () -> CsvParser.parse("id,note\n1,\"never closed"));
    }
}