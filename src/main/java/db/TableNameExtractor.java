package db;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TableNameExtractor {

    private static final String NAME = "(\"[^\"]+\"|[A-Za-z_][A-Za-z0-9_$]*)";
    private static final Pattern CREATE_TABLE = Pattern.compile(
            "^\\s*CREATE\\s+(?:UNLOGGED\\s+)?TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?" + NAME + "(?:\\s*\\.\\s*" + NAME + ")?",
            Pattern.CASE_INSENSITIVE);
    private static final int FIRST_NAME_GROUP = 1;
    private static final int QUALIFIED_NAME_GROUP = 2;
    private static final String IDENTIFIER_QUOTE = "\"";

    public Optional<String> extract(String statement) {
        Matcher matcher = CREATE_TABLE.matcher(statement);
        if (!matcher.find()) {
            return Optional.empty();
        }
        String qualifiedPart = matcher.group(QUALIFIED_NAME_GROUP);
        String rawName = qualifiedPart != null ? qualifiedPart : matcher.group(FIRST_NAME_GROUP);
        return Optional.of(normalize(rawName));
    }

    // PostgreSQL folds unquoted names to lower case and keeps quoted names exactly as written.
    private String normalize(String rawName) {
        if (rawName.startsWith(IDENTIFIER_QUOTE)) {
            return rawName.substring(1, rawName.length() - 1);
        }
        return rawName.toLowerCase(Locale.ROOT);
    }
}
