package com.example.infrastructure.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class EnvironmentConfig {
    private final Map<String, String> values;

    private EnvironmentConfig(Map<String, String> values) {
        this.values = Map.copyOf(values);
    }

    public static EnvironmentConfig load() {
        Map<String, String> values = new HashMap<>();
        Path dotenvPath = Path.of(".env");

        if (Files.exists(dotenvPath)) {
            loadDotenvFile(dotenvPath, values);
        }

        values.putAll(System.getenv());
        return new EnvironmentConfig(values);
    }

    public String require(String key) {
        String value = values.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Falta la variable de entorno obligatoria: " + key);
        }
        return value;
    }

    public String getOrDefault(String key, String defaultValue) {
        String value = values.get(key);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    public int requirePositiveInt(String key) {
        int value;
        try {
            value = Integer.parseInt(require(key));
        } catch (NumberFormatException e) {
            throw new IllegalStateException("La variable " + key + " debe ser un entero positivo", e);
        }
        if (value <= 0) {
            throw new IllegalStateException("La variable " + key + " debe ser un entero positivo");
        }
        return value;
    }

    public boolean getBooleanOrDefault(String key, boolean defaultValue) {
        String value = values.get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalStateException("La variable " + key + " debe ser true o false");
    }

    private static void loadDotenvFile(Path path, Map<String, String> values) {
        try {
            List<String> lines = Files.readAllLines(path);
            for (int index = 0; index < lines.size(); index++) {
                String line = lines.get(index).trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }

                int separator = line.indexOf('=');
                if (separator <= 0) {
                    throw new IllegalArgumentException(
                            "Formato inválido en " + path + " línea " + (index + 1)
                    );
                }

                String key = line.substring(0, separator).trim();
                if (!key.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                    throw new IllegalArgumentException(
                            "Nombre de variable inválido en " + path + " línea " + (index + 1)
                    );
                }

                String value = line.substring(separator + 1).trim();
                if (value.length() >= 2
                        && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
                    value = value.substring(1, value.length() - 1);
                }
                values.put(key, value);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el archivo " + path, e);
        }
    }
}
