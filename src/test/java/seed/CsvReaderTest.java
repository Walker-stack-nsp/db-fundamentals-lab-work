package seed;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CsvReaderTest {

    private static final String MALFORMED_FILE = "csv/too-many-fields.csv";

    @Test
    void namesTheFileAndRecordButNeverEchoesPersonalData() {
        SeedDataException failure =
                assertThrows(SeedDataException.class, () -> new CsvReader().read(MALFORMED_FILE));

        assertEquals("Record 1 of csv/too-many-fields.csv has 3 fields but the file has 2 columns",
                failure.getMessage());
        assertFalse(failure.getMessage().contains("Abena"));
        assertFalse(failure.getMessage().contains("osei.g@example.com"));
    }
}