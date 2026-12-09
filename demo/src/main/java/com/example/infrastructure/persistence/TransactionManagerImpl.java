package com.example.infrastructure.persistence;

import com.example.application.port.TransactionManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.Supplier;

public class TransactionManagerImpl implements TransactionManager {

    private final DataSource dataSource;
    private final ConnectionBinder connectionBinder;
    private final TransactionGate transactionGate;

    public TransactionManagerImpl(DataSource dataSource, ConnectionBinder connectionBinder,
                                  TransactionGate transactionGate) {
        this.dataSource = dataSource;
        this.connectionBinder = connectionBinder;
        this.transactionGate = transactionGate;
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        transactionGate.acquire();
        try {
            try (Connection connection = dataSource.getConnection()) {
                connectionBinder.bind(connection);
                Throwable transactionFailure = null;
                try {
                    connection.setAutoCommit(false);
                    T result = work.get();
                    connection.commit();
                    return result;
                } catch (SQLException | RuntimeException | Error e) {
                    transactionFailure = e;
                    rollback(connection, e);
                    throw e;
                } finally {
                    connectionBinder.unbind();
                    restoreAutoCommit(connection, transactionFailure);
                }
            } catch (SQLException e) {
                throw new RuntimeException("Error al ejecutar la transacción", e);
            }
        } finally {
            transactionGate.release();
        }
    }

    private void rollback(Connection connection, Throwable transactionFailure) {
        try {
            connection.rollback();
        } catch (SQLException sqlException) {
            transactionFailure.addSuppressed(sqlException);
        }
    }

    private void restoreAutoCommit(Connection connection, Throwable transactionFailure) {
        try {
            connection.setAutoCommit(true);
        } catch (SQLException cleanupFailure) {
            if (transactionFailure != null) {
                transactionFailure.addSuppressed(cleanupFailure);
                return;
            }
            throw new RuntimeException("No se pudo restaurar el modo auto-commit", cleanupFailure);
        }
    }
}
