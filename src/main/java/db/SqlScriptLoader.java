package db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class SqlScriptLoader {

    public String load(String resourceName) {
        ClassLoader classLoader = SqlScriptLoader.class.getClassLoader();
        try (InputStream input = classLoader.getResourceAsStream(resourceName)) {
            if (input == null) {
                throw new DatabaseInitializationException("SQL script not found on classpath: " + resourceName);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new DatabaseInitializationException("Could not read SQL script: " + resourceName, exception);
        }
    }
}
