package seed;

public class SeedDataException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SeedDataException(String message) {
        super(message);
    }

    public SeedDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
