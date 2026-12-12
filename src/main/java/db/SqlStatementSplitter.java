package db;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A plain split on ";" would break function bodies and quoted text, so this walks the script
 * and only ends a statement on a semicolon outside quotes and comments.
 */
public final class SqlStatementSplitter {

    private static final char STATEMENT_TERMINATOR = ';';
    private static final char SINGLE_QUOTE = '\'';
    private static final char DOUBLE_QUOTE = '"';
    private static final char DOLLAR = '$';
    private static final char NEW_LINE = '\n';
    private static final char SPACE = ' ';
    private static final String LINE_COMMENT_START = "--";
    private static final String BLOCK_COMMENT_START = "/*";
    private static final String BLOCK_COMMENT_END = "*/";
    private static final Pattern DOLLAR_QUOTE_TAG = Pattern.compile("\\$(?:[A-Za-z_][A-Za-z0-9_]*)?\\$");

    public List<String> split(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int index = 0;
        while (index < script.length()) {
            index = consumeNext(script, index, current, statements);
        }
        addIfNotBlank(statements, current);
        return statements;
    }

    private int consumeNext(String script, int index, StringBuilder current, List<String> statements) {
        char character = script.charAt(index);
        if (script.startsWith(LINE_COMMENT_START, index)) {
            return skipLineComment(script, index);
        }
        if (script.startsWith(BLOCK_COMMENT_START, index)) {
            return skipBlockComment(script, index, current);
        }
        if (character == SINGLE_QUOTE || character == DOUBLE_QUOTE) {
            return copyQuoted(script, index, character, current);
        }
        if (startsDollarQuote(script, index)) {
            return copyDollarQuoted(script, index, current);
        }
        if (character == STATEMENT_TERMINATOR) {
            addIfNotBlank(statements, current);
            current.setLength(0);
            return index + 1;
        }
        current.append(character);
        return index + 1;
    }

    private int skipLineComment(String script, int start) {
        int lineEnd = script.indexOf(NEW_LINE, start);
        if (lineEnd < 0) {
            return script.length();
        }
        return lineEnd;
    }

    private int skipBlockComment(String script, int start, StringBuilder current) {
        int commentEnd = script.indexOf(BLOCK_COMMENT_END, start + BLOCK_COMMENT_START.length());
        if (commentEnd < 0) {
            throw new DatabaseInitializationException("Unterminated block comment at position " + start);
        }
        // A space keeps the words on either side of the comment apart.
        current.append(SPACE);
        return commentEnd + BLOCK_COMMENT_END.length();
    }

    private int copyQuoted(String script, int start, char quote, StringBuilder current) {
        current.append(quote);
        int index = start + 1;
        while (index < script.length()) {
            char character = script.charAt(index);
            current.append(character);
            index++;
            if (character == quote && !isDoubledQuote(script, index, quote)) {
                return index;
            }
            if (character == quote) {
                current.append(quote);
                index++;
            }
        }
        throw new DatabaseInitializationException("Unterminated quoted text at position " + start);
    }

    private boolean isDoubledQuote(String script, int index, char quote) {
        return index < script.length() && script.charAt(index) == quote;
    }

    private boolean startsDollarQuote(String script, int index) {
        if (script.charAt(index) != DOLLAR) {
            return false;
        }
        // PostgreSQL allows $ inside identifiers such as a$b; only a $ that starts a token opens a quote.
        if (index > 0 && isIdentifierCharacter(script.charAt(index - 1))) {
            return false;
        }
        return dollarQuoteMatcherAt(script, index).lookingAt();
    }

    private int copyDollarQuoted(String script, int start, StringBuilder current) {
        Matcher tagMatcher = dollarQuoteMatcherAt(script, start);
        tagMatcher.lookingAt();
        String tag = tagMatcher.group();
        int closingTag = script.indexOf(tag, start + tag.length());
        if (closingTag < 0) {
            throw new DatabaseInitializationException("Unterminated dollar-quoted text at position " + start);
        }
        int end = closingTag + tag.length();
        current.append(script, start, end);
        return end;
    }

    private Matcher dollarQuoteMatcherAt(String script, int index) {
        return DOLLAR_QUOTE_TAG.matcher(script).region(index, script.length());
    }

    private boolean isIdentifierCharacter(char character) {
        return Character.isLetterOrDigit(character) || character == '_' || character == DOLLAR;
    }

    private void addIfNotBlank(List<String> statements, StringBuilder current) {
        String statement = current.toString().strip();
        if (!statement.isEmpty()) {
            statements.add(statement);
        }
    }
}
