package com.example;

import com.example.application.ProcessTaskUseCase;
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
import com.example.infrastructure.persistence.TransactionGate;
import com.example.infrastructure.persistence.TransactionManagerImpl;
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
import java.util.concurrent.atomic.AtomicInteger;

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

            ProcessTaskUseCase useCase = new ProcessTaskUseCase(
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

    private static int processConcurrently(ProcessTaskUseCase useCase, int workerThreads) {
        ExecutorService executor = Executors.newFixedThreadPool(workerThreads);
        AtomicInteger processedCount = new AtomicInteger();
        try {
            List<Future<?>> results = new ArrayList<>(workerThreads);
            for (int i = 0; i < workerThreads; i++) {
                results.add(executor.submit(() -> {
                    while (useCase.processNext()) {
                        processedCount.incrementAndGet();
                    }
                }));
            }

            executor.shutdown();
            if (!executor.awaitTermination(1, TimeUnit.MINUTES)) {
                executor.shutdownNow();
                if (!executor.awaitTermination(1, TimeUnit.MINUTES)) {
                    throw new IllegalStateException("Los hilos del worker no pudieron detenerse");
                }
                throw new IllegalStateException("Los hilos del worker excedieron el tiempo esperado");
            }

            List<Throwable> failures = new ArrayList<>();
            for (Future<?> result : results) {
                try {
                    result.get();
                } catch (ExecutionException e) {
                    failures.add(e.getCause() == null ? e : e.getCause());
                }
            }
            if (!failures.isEmpty()) {
                IllegalStateException failure = new IllegalStateException(
                        "Fallaron " + failures.size() + " hilo(s) del worker; se completaron "
                                + processedCount.get() + " tareas antes del error",
                        failures.get(0)
                );
                failures.stream().skip(1).forEach(failure::addSuppressed);
                throw failure;
            }
            return processedCount.get();
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Ejecución del worker interrumpida", e);
        } finally {
            if (!executor.isTerminated()) {
                executor.shutdownNow();
            }
        }
    }
}