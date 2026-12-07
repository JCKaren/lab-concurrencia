package com.example.infrastructure.config;

public record DatabaseConfig(String host, String port, String name, String user, String password, int poolSize) {
    
    public static DatabaseConfig fromEnv() {
        String host = requiredEnv("DB_HOST");
        String port = requiredEnv("DB_PORT");
        String name = requiredEnv("DB_NAME");
        String user = requiredEnv("DB_USER");
        String password = requiredEnv("DB_PASSWORD");
        int poolSize = Integer.parseInt(requiredEnv("DB_POOL_SIZE"));
        return new DatabaseConfig(host, port, name, user, password, poolSize);
    }

    public String jdbcUrl() {
        return String.format("jdbc:postgresql://%s:%s/%s", host, port, name);
    }

    private static String requiredEnv(String key){
        String value = System.getenv(key);
        if (value == null || value.isEmpty()) {
            throw new IllegalStateException("Falta la variable de entorno obligatoria: " + key);
        }
        return value;
    }
}
