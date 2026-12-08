package com.example.infrastructure.config;

public record DatabaseConfig(String host, String port, String name, String user, String password, int poolSize) {

    public static DatabaseConfig from(EnvironmentConfig environment) {
        String host = environment.require("DB_HOST");
        String port = environment.require("DB_PORT");
        String name = environment.require("DB_NAME");
        String user = environment.require("DB_USER");
        String password = environment.require("DB_PASSWORD");
        int poolSize = Integer.parseInt(environment.require("DB_POOL_SIZE"));
        return new DatabaseConfig(host, port, name, user, password, poolSize);
    }

    public String jdbcUrl() {
        return String.format("jdbc:postgresql://%s:%s/%s", host, port, name);
    }
}
