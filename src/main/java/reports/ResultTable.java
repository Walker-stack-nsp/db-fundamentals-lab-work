package reports;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record ResultTable(List<String> columns, List<List<String>> rows) {

    private static final String COLUMN_GAP = "  ";
    private static final String EMPTY_VALUE = "";
    private static final String NEW_LINE = System.lineSeparator();

    public ResultTable {
        columns = List.copyOf(columns);
        List<List<String>> copiedRows = new ArrayList<>();
        for (List<String> row : rows) {
            // List.copyOf rejects nulls, and a SQL NULL is a legitimate value in a result.
            copiedRows.add(Collections.unmodifiableList(new ArrayList<>(row)));
        }
        rows = List.copyOf(copiedRows);
    }

    public List<String> column(String name) {
        int index = columns.indexOf(name);
        if (index < 0) {
            throw new ReportQueryException("Result has no column named " + name + "; columns are " + columns);
        }
        List<String> values = new ArrayList<>();
        for (List<String> row : rows) {
            values.add(row.get(index));
        }
        return values;
    }

    public String toText() {
        int[] widths = columnWidths();
        StringBuilder text = new StringBuilder(formatLine(columns, widths));
        for (List<String> row : rows) {
            text.append(NEW_LINE).append(formatLine(row, widths));
        }
        return text.toString();
    }

    private int[] columnWidths() {
        int[] widths = new int[columns.size()];
        for (int index = 0; index < columns.size(); index++) {
            widths[index] = columns.get(index).length();
            for (List<String> row : rows) {
                widths[index] = Math.max(widths[index], displayed(row.get(index)).length());
            }
        }
        return widths;
    }

    private String formatLine(List<String> values, int[] widths) {
        StringBuilder line = new StringBuilder();
        for (int index = 0; index < values.size(); index++) {
            line.append(String.format("%-" + widths[index] + "s", displayed(values.get(index))));
            if (index < values.size() - 1) {
                line.append(COLUMN_GAP);
            }
        }
        return line.toString().stripTrailing();
    }

    // SQL NULL arrives as a Java null; it is shown as an empty cell rather than the word "null".
    private String displayed(String value) {
        if (value == null) {
            return EMPTY_VALUE;
        }
        return value;
    }
}
