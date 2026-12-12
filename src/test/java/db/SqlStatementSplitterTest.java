package db;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SqlStatementSplitterTest {

    private final SqlStatementSplitter splitter = new SqlStatementSplitter();

    @Test
    void splitsStatementsOnSemicolons() {
        List<String> statements = splitter.split("CREATE TABLE a (id INT); CREATE TABLE b (id INT);");

        assertEquals(List.of("CREATE TABLE a (id INT)", "CREATE TABLE b (id INT)"), statements);
    }

    @Test
    void keepsSemicolonsInsideStringLiterals() {
        List<String> statements = splitter.split("INSERT INTO t VALUES ('a;b', 'it''s; fine');");

        assertEquals(List.of("INSERT INTO t VALUES ('a;b', 'it''s; fine')"), statements);
    }

    @Test
    void keepsDollarQuotedFunctionBodyWhole() {
        String function = "CREATE FUNCTION f() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RETURN NEW; END; $$";

        List<String> statements = splitter.split(function + "; SELECT 1;");

        assertEquals(List.of(function, "SELECT 1"), statements);
    }

    @Test
    void leavesOutLineAndBlockComments() {
        String script = "-- a comment; with a semicolon\nSELECT /* also; ignored */ 1;";

        List<String> statements = splitter.split(script);

        assertEquals(1, statements.size());
        assertEquals("SELECT 1", withSingleSpaces(statements.get(0)));
    }

    @Test
    void doesNotTreatDollarInsideAnIdentifierAsAQuote() {
        List<String> statements = splitter.split("SELECT a$b$ FROM t; SELECT 2;");

        assertEquals(List.of("SELECT a$b$ FROM t", "SELECT 2"), statements);
    }

    @Test
    void rejectsUnterminatedDollarQuote() {
        assertThrows(DatabaseInitializationException.class, () -> splitter.split("SELECT $$ never closed;"));
    }

    // Comments are replaced by whitespace, so how many spaces remain is not part of the behaviour under test.
    private String withSingleSpaces(String statement) {
        return statement.replaceAll("\\s+", " ");
    }
}