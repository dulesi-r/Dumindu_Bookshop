package lk.dumindu.bookshop.config;

import java.io.InputStream;
import java.util.Properties;

public final class AppConfig {
    private static final Properties PROPS = new Properties();
    private AppConfig() {}

    public static void load() {
        try (InputStream in = AppConfig.class.getResourceAsStream("/db/db.properties")) {
            if (in != null) PROPS.load(in);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to load database configuration", e);
        }
    }
    public static String get(String key, String fallback) {
        return PROPS.getProperty(key, System.getenv().getOrDefault(key.toUpperCase().replace('.', '_'), fallback));
    }
}
