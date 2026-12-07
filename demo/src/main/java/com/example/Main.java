package com.example;

import com.example.application.ProcessTaskUserCase;
import com.example.application.processor.UpperCaseProcessor;
import com.example.application.port.LogWriter;
import com.example.application.port.TaskProcessor;
import com.example.application.repository.InputRepository;
import com.example.application.repository.ResultRepository;
import com.example.infrastructure.config.DataSourceFactory;
import com.example.infrastructure.config.DatabaseConfig;
import com.example.infrastructure.persistence.ConnectionProviderImpl;
import com.example.infrastructure.persistence.TransactionManagerImpl;
import com.example.infrastructure.persistence.repositoryimpl.InputRepositoryImpl;
import com.example.infrastructure.persistence.repositoryimpl.ResultRepositoryImpl;
import com.zaxxer.hikari.HikariDataSource;

public class Main {
    public static void main(String[] args) {
        String workerId = System.getenv("WORKER_ID");
        if (workerId == null || workerId.isBlank()) {
            workerId = System.getenv().getOrDefault("HOSTNAME", "worker-local");
        }

        try (HikariDataSource dataSource = DataSourceFactory.create(DatabaseConfig.fromEnv())) {
            ConnectionProviderImpl connectionProvider = new ConnectionProviderImpl();
            TransactionManagerImpl transactionManager =
                    new TransactionManagerImpl(dataSource, connectionProvider);
            InputRepository inputRepository = new InputRepositoryImpl(connectionProvider);
            ResultRepository resultRepository = new ResultRepositoryImpl(connectionProvider);
            TaskProcessor taskProcessor = new UpperCaseProcessor();
            LogWriter logWriter = System.out::println;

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