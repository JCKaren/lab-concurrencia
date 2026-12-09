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
import com.example.infrastructure.file.UnlockedFileLogWriter;
import com.example.infrastructure.persistence.ConnectionProviderImpl;
import com.example.infrastructure.persistence.SemaphoreTransactionGate;
import com.example.infrastructure.persistence.TransactionManagerImpl;
import com.example.infrastructure.persistence.TransactionGate;
import com.example.infrastructure.persistence.UnrestrictedTransactionGate;
import com.example.infrastructure.persistence.repositoryimpl.InputRepositoryImpl;
import com.example.infrastructure.persistence.repositoryimpl.ResultRepositoryImpl;
import com.zaxxer.hikari.HikariDataSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

public class Main {
    public static void main(String[] args) {
        EnvironmentConfig environment = EnvironmentConfig.load();
        String workerId = environment.getOrDefault(
                "WORKER_ID",
                environment.getOrDefault("HOSTNAME", "worker-local")
        );
        int workerThreads = environment.requirePositiveInt("WORKER_THREADS");
        boolean useLocks = environment.getBooleanOrDefault("USE_LOCKS", true);
        TransactionGate transactionGate = useLocks
                ? new SemaphoreTransactionGate(new Semaphore(
                        environment.requirePositiveInt("DB_MAX_CONCURRENT_TRANSACTIONS"),
                        true
                ))
                : new UnrestrictedTransactionGate();

        try (HikariDataSource dataSource = DataSourceFactory.create(DatabaseConfig.from(environment))) {
            ConnectionProviderImpl connectionProvider = new ConnectionProviderImpl();
            TransactionManagerImpl transactionManager =
                    new TransactionManagerImpl(dataSource, connectionProvider, transactionGate);
            InputRepository inputRepository = new InputRepositoryImpl(connectionProvider, useLocks);
            ResultRepository resultRepository = new ResultRepositoryImpl(connectionProvider);
            TaskProcessor taskProcessor = new UpperCaseProcessor();
            Path logPath = Path.of(environment.require("SHARED_LOG_PATH"));
            LogWriter logWriter = useLocks
                    ? new LockedFileLogWriter(logPath)
                    : new UnlockedFileLogWriter(logPath);

            ProcessTaskUserCase useCase = new ProcessTaskUserCase(
                    transactionManager,
                    inputRepository,
                    resultRepository,
                    taskProcessor,
                    logWriter,
                    workerId
            );

            int processed = processConcurrently(useCase, workerThreads);
            System.out.printf(
                    "worker=%s threads=%d locks=%s processed | %d%n",
                    workerId,
                    workerThreads,
                    useLocks,
                    processed
            );
        }
    }

    private static int processConcurrently(ProcessTaskUserCase useCase, int workerThreads) {
        ExecutorService executor = Executors.newFixedThreadPool(workerThreads);
        try {
            List<Future<Integer>> results = new ArrayList<>(workerThreads);
            for (int i = 0; i < workerThreads; i++) {
                results.add(executor.submit(() -> {
                    int processed = 0;
                    while (useCase.processNext()) {
                        processed++;
                    }
                    return processed;
                }));
            }

            executor.shutdown();
            int totalProcessed = 0;
            for (Future<Integer> result : results) {
                totalProcessed += result.get();
            }
            if (!executor.awaitTermination(1, TimeUnit.MINUTES)) {
                throw new IllegalStateException("Los hilos del worker no terminaron dentro del tiempo esperado");
            }
            return totalProcessed;
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Ejecución del worker interrumpida", e);
        } catch (ExecutionException e) {
            executor.shutdownNow();
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("Falló un hilo del worker", cause);
        } finally {
            if (!executor.isTerminated()) {
                executor.shutdownNow();
            }
        }
    }
}