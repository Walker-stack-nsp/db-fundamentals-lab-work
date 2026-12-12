package seed;

import java.util.ArrayList;
import java.util.List;

/**
 * Notes in the seed data contain commas inside quoted fields, so a plain split on "," would shift
 * every column after them. This follows the CSV quoting rules instead. Each call to parse works on a
 * fresh, private instance, so no parsing state is ever shared or reused.
 */
public final class CsvParser {

    private static final char COMMA = ',';
    private static final char QUOTE = '"';
    private static final char CARRIAGE_RETURN = '\r';
    private static final char LINE_FEED = '\n';

    private final String text;
    private final List<List<String>> records = new ArrayList<>();
    private List<String> currentRecord = new ArrayList<>();
    private final StringBuilder currentField = new StringBuilder();
    private boolean recordStarted;
    private int position;

    private CsvParser(String text) {
        this.text = text;
    }

    public static List<List<String>> parse(String text) {
        return new CsvParser(text).parseAllRecords();
    }

    private List<List<String>> parseAllRecords() {
        while (position < text.length()) {
            consumeNextCharacter();
        }
        finishLastRecord();
        return records;
    }

    private void consumeNextCharacter() {
        char character = text.charAt(position);
        position++;
        if (character != LINE_FEED && character != CARRIAGE_RETURN) {
            recordStarted = true;
        }
        if (character == QUOTE) {
            consumeQuotedText();
        } else if (character == COMMA) {
            endField();
        } else if (character == LINE_FEED) {
            endRecord();
        } else if (character != CARRIAGE_RETURN) {
            currentField.append(character);
        }
    }

    private void consumeQuotedText() {
        while (position < text.length()) {
            char character = text.charAt(position);
            position++;
            if (character != QUOTE) {
                currentField.append(character);
            } else if (position < text.length() && text.charAt(position) == QUOTE) {
                currentField.append(QUOTE);
                position++;
            } else {
                return;
            }
        }
        throw new SeedDataException("Unterminated quoted field in seed file");
    }

    private void endField() {
        currentRecord.add(currentField.toString());
        currentField.setLength(0);
    }

    private void endRecord() {
        endField();
        records.add(currentRecord);
        currentRecord = new ArrayList<>();
        recordStarted = false;
    }

    // A last line with no newline after it is still a record, even when its only field is an empty
    // quoted value (""), which leaves nothing in the field buffer to show that a record began.
    private void finishLastRecord() {
        if (recordStarted) {
            endRecord();
        }
    }
}