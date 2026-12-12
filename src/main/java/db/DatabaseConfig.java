package db;

import io.github.cdimascio.dotenv.Dotenv;

/**
 * Reads DB_URL, DB_USER and DB_PASSWORD from the project's .env file, as described in README.md;
 * .env.example shows the expected format.
 */
public final class DatabaseConfig {

    private static final String URL_KEY = "DB_URL";
    private static final String USER_KEY = "DB_USER";
    private static final String PASSWORD_KEY = "DB_PASSWORD";

    private final String url;
    private final String user;
    private final String password;

    private DatabaseConfig(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    // A missing .env is allowed because real environment variables, which dotenv checks first,
    // can supply the same keys on a machine without the file.
    public static DatabaseConfig fromEnvironment() {
        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();
        return new DatabaseConfig(
                requireSetting(dotenv, URL_KEY),
                requireSetting(dotenv, USER_KEY),
                requireSetting(dotenv, PASSWORD_KEY));
    }

    public String url() {
        return url;
    }

    public String user() {
        return user;
    }

    public String password() {
        return password;
    }

    private static String requireSetting(Dotenv dotenv, String key) {
        String value = dotenv.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing database setting " + key + " in .env or the environment");
        }
        return value.trim();
    }
}