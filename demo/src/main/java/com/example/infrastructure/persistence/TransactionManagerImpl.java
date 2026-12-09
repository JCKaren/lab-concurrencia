package com.example.infrastructure.persistence;

import com.example.application.port.TransactionManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

public class TransactionManagerImpl implements TransactionManager {

    private final DataSource dataSource;
    private final ConnectionProviderImpl connectionProviderImpl;
    private final Semaphore transactionSemaphore;

    public TransactionManagerImpl(DataSource dataSource, ConnectionProviderImpl connectionProviderImpl,
                                  Semaphore transactionSemaphore) {
        this.dataSource = dataSource;
        this.connectionProviderImpl = connectionProviderImpl;
        this.transactionSemaphore = transactionSemaphore;
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        acquireTransactionPermit();
        try {
            try (Connection connection = dataSource.getConnection()) {
                connectionProviderImpl.bind(connection);
                try {
                    connection.setAutoCommit(false);
                    T result = work.get();
                    connection.commit();
                    return result;
                } catch (SQLException | RuntimeException e) {
                    rollback(connection, e);
                    throw e;
                } finally {
                    connectionProviderImpl.unbind();
                    connection.setAutoCommit(true);
                }
            } catch (SQLException e) {
                throw new RuntimeException("Error al ejecutar la transacción", e);
            }
        } finally {
            transactionSemaphore.release();
        }
    }

    private void acquireTransactionPermit() {
        try {
            transactionSemaphore.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Hilo interrumpido al esperar permiso para transaccionar", e);
        }
    }

    private void rollback(Connection connection, Exception e) {
        try {
            connection.rollback();
        } catch (SQLException sqlException) {
            sqlException.addSuppressed(e);
            throw new RuntimeException("Error durante rollback", sqlException);
        }
    }
}
