package db;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TableNameExtractorTest {

    private final TableNameExtractor extractor = new TableNameExtractor();

    @Test
    void readsPlainCreateTable() {
        assertEquals(Optional.of("family"), extractor.extract("CREATE TABLE family (id UUID)"));
    }

    @Test
    void readsCreateTableIfNotExistsInAnyCase() {
        assertEquals(Optional.of("hourly_rate"), extractor.extract("create table if not exists Hourly_Rate (id UUID)"));
    }

    @Test
    void usesTheTablePartOfASchemaQualifiedName() {
        assertEquals(Optional.of("student"), extractor.extract("CREATE TABLE public.student (id UUID)"));
    }

    @Test
    void keepsQuotedNamesExactlyAsWritten() {
        assertEquals(Optional.of("Audit Log"), extractor.extract("CREATE TABLE \"Audit Log\" (id UUID)"));
    }

    @Test
    void ignoresStatementsThatAreNotCreateTable() {
        assertEquals(Optional.empty(), extractor.extract("CREATE INDEX idx_student_family_id ON student (family_id)"));
    }
}
