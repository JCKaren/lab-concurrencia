package com.example.infrastructure.config;

public record DatabaseConfig(String host, String port, String name, String user, String password, int poolSize) {
    
    public static DatabaseConfig fromEnv() {
        String host = System.getenv("DB_HOST");
        String port = System.getenv("DB_PORT");
        String name = System.getenv("DB_NAME");
        String user = System.getenv("DB_USER");
        String password = System.getenv("DB_PASSWORD");
        int poolSize = Integer.parseInt(System.getenv("DB_POOL_SIZE"));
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
