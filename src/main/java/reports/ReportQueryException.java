package reports;

public class ReportQueryException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ReportQueryException(String message) {
        super(message);
    }

    public ReportQueryException(String message, Throwable cause) {
        super(message, cause);
    }
}
