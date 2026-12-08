package com.example;

import com.example.application.ProcessTaskUserCase;
import com.example.application.processor.UpperCaseProcessor;
import com.example.application.port.LogWriter;
import com.example.application.port.TaskProcessor;
import com.example.application.repository.InputRepository;
import com.example.application.repository.ResultRepository;
import com.example.infrastructure.config.DataSourceFactory;
import com.example.infrastructure.config.DatabaseConfig;
import com.example.infrastructure.config.EnvironmentConfig;
import com.example.infrastructure.file.LockedFileLogWriter;
import com.example.infrastructure.persistence.ConnectionProviderImpl;
import com.example.infrastructure.persistence.TransactionManagerImpl;
import com.example.infrastructure.persistence.repositoryimpl.InputRepositoryImpl;
import com.example.infrastructure.persistence.repositoryimpl.ResultRepositoryImpl;
import com.zaxxer.hikari.HikariDataSource;

import java.nio.file.Path;

public class Main {
    public static void main(String[] args) {
        EnvironmentConfig environment = EnvironmentConfig.load();
        String workerId = environment.getOrDefault(
                "WORKER_ID",
                environment.getOrDefault("HOSTNAME", "worker-local")
        );

        try (HikariDataSource dataSource = DataSourceFactory.create(DatabaseConfig.from(environment))) {
            ConnectionProviderImpl connectionProvider = new ConnectionProviderImpl();
            TransactionManagerImpl transactionManager =
                    new TransactionManagerImpl(dataSource, connectionProvider);
            InputRepository inputRepository = new InputRepositoryImpl(connectionProvider);
            ResultRepository resultRepository = new ResultRepositoryImpl(connectionProvider);
            TaskProcessor taskProcessor = new UpperCaseProcessor();
            LogWriter logWriter = new LockedFileLogWriter(Path.of(environment.require("SHARED_LOG_PATH")));

            ProcessTaskUserCase useCase = new ProcessTaskUserCase(
                    transactionManager,
                    inputRepository,
                    resultRepository,
                    taskProcessor,
                    logWriter,
                    workerId
            );

            int processed = 0;
            while (useCase.processNext()) {
                processed++;
            }
            System.out.printf("worker=%s processed | %d%n", workerId, processed);
        }
    }
}