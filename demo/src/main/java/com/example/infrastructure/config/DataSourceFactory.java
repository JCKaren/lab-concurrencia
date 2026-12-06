package com.example.infrastructure.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;

public class DataSourceFactory {
    
    private DataSourceFactory() {
        // Private constructor to prevent instantiation
    }

    public static DataSource create(DatabaseConfig dataBaseConfig) {
        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(dataBaseConfig.jdbcUrl());
        hikariConfig.setUsername(dataBaseConfig.user());
        hikariConfig.setPassword(dataBaseConfig.password());
        hikariConfig.setMaximumPoolSize(dataBaseConfig.poolSize());
        return new HikariDataSource(hikariConfig);
    }
}
