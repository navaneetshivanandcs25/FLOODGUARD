package com.floodguard.app;

import com.floodguard.exception.DatabaseException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Loads externalized database configuration from local properties files or environment variables.
 * Keeps credentials strictly out of compiled source code.
 */
public final class AppConfig {

    private static final String DEFAULT_CONFIG_PATH = "config/db.properties";

    private final String dbUrl;
    private final String dbUser;
    private final String dbPassword;

    private AppConfig(String dbUrl, String dbUser, String dbPassword) {
        this.dbUrl = dbUrl;
        this.dbUser = dbUser;
        this.dbPassword = dbPassword;
    }

    /**
     * Loads configuration from {@code config/db.properties} (or path specified via
     * {@code -Dfloodguard.config=...}) with environment variable overrides.
     *
     * @return validated {@link AppConfig} instance
     */
    public static AppConfig load() {
        String customPath = System.getProperty("floodguard.config", DEFAULT_CONFIG_PATH);
        return load(Path.of(customPath));
    }

    /**
     * Loads configuration from the specified properties file with environment variable overrides.
     *
     * @param configPath path to the properties file
     * @return validated {@link AppConfig} instance
     */
    public static AppConfig load(Path configPath) {
        Properties props = new Properties();
        if (Files.exists(configPath)) {
            try (InputStream in = Files.newInputStream(configPath)) {
                props.load(in);
            } catch (IOException ex) {
                throw new DatabaseException("Failed to read database config file: " + configPath, ex);
            }
        }

        String url = resolve("FLOODGUARD_DB_URL", props.getProperty("db.url"));
        String user = resolve("FLOODGUARD_DB_USER", props.getProperty("db.user"));
        String password = resolve("FLOODGUARD_DB_PASSWORD", props.getProperty("db.password"));

        if (isBlank(url) || isBlank(user) || password == null) {
            throw new DatabaseException(
                "Missing database configuration. Provide config/db.properties (see config/db.properties.example) "
                    + "or set FLOODGUARD_DB_URL, FLOODGUARD_DB_USER, and FLOODGUARD_DB_PASSWORD."
            );
        }
        return new AppConfig(url.trim(), user.trim(), password);
    }

    private static String resolve(String envKey, String propValue) {
        String env = System.getenv(envKey);
        return !isBlank(env) ? env : propValue;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public String getDbUrl() {
        return dbUrl;
    }

    public String getDbUser() {
        return dbUser;
    }

    public String getDbPassword() {
        return dbPassword;
    }
}
