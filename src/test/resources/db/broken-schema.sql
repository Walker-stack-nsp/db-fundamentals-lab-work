-- Used by DatabaseInitializerTest: the second statement fails, so the first must be rolled back.
CREATE TABLE IF NOT EXISTS probe_table (
    id INTEGER PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS broken_table (
    id INTEGER REFERENCES table_that_does_not_exist (id)
);
