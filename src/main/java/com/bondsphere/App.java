package com.bondsphere;

import com.bondsphere.app.BondSphereCli;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

public final class App {

    private static final String RESOURCE = "/bondsphere.properties";

    private App() {
    }

    public static void main(String[] args) {
        if (args != null && args.length > 0 && "version".equalsIgnoreCase(args[0])) {
            System.out.println(banner());
            return;
        }
        BondSphereCli.run(args);
    }

    static String banner() {
        Properties properties = load();
        return properties.getProperty("name") + " " + properties.getProperty("version");
    }

    private static Properties load() {
        try (InputStream input = App.class.getResourceAsStream(RESOURCE)) {
            if (input == null) {
                throw new IllegalStateException("Missing resource: " + RESOURCE);
            }
            Properties properties = new Properties();
            properties.load(input);
            return properties;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + RESOURCE, e);
        }
    }
}
