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

    @Test
    void keepsALastQuotedFieldThatHasNoNewlineAfterIt() {
        List<List<String>> records = CsvParser.parse("id,note\n1,\"last one, no newline\"");

        assertEquals(List.of(List.of("id", "note"), List.of("1", "last one, no newline")), records);
    }

    @Test
    void keepsALastRecordWhoseOnlyFieldIsAnEmptyQuotedValue() {
        List<List<String>> records = CsvParser.parse("note\n\"\"");

        assertEquals(List.of(List.of("note"), List.of("")), records);
    }

    @Test
    void doesNotAddAnEmptyRecordForATrailingNewline() {
        List<List<String>> records = CsvParser.parse("id,note\r\n1,\"done\"\r\n");

        assertEquals(List.of(List.of("id", "note"), List.of("1", "done")), records);
    }
}