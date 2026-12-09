package com.example.infrastructure.persistence.repositoryimpl;

import com.example.application.repository.InputRepository;
import com.example.domain.InputTask;
import com.example.domain.TaskStatus;
import com.example.infrastructure.persistence.ConnectionProvider;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

public class InputRepositoryImpl implements InputRepository {

    private static final String SELECT_NEXT_PENDING_WITH_LOCKS = """
            SELECT id, description
            FROM input
            WHERE status = ?
            ORDER BY id
            LIMIT 1
            FOR UPDATE SKIP LOCKED
            """;

    private static final String SELECT_NEXT_PENDING_WITHOUT_LOCKS = """
            SELECT id, description
            FROM input
            WHERE status = ?
            ORDER BY id
            LIMIT 1
            """;

    private final ConnectionProvider connectionProvider;
    private final String selectNextPending;

    private static final String UPDATE_STATUS = """
            UPDATE input
            SET status = ?
            WHERE id = ?
            """;

    public InputRepositoryImpl(ConnectionProvider connectionProvider, boolean useLocks) {
        this.connectionProvider = connectionProvider;
        this.selectNextPending = useLocks
                ? SELECT_NEXT_PENDING_WITH_LOCKS
                : SELECT_NEXT_PENDING_WITHOUT_LOCKS;
    }

    @Override
    public Optional<InputTask> findNextPending() {
        try (PreparedStatement statement = connectionProvider.currentConnection().prepareStatement(selectNextPending)) {
            statement.setString(1, TaskStatus.PENDING.lowercase());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapRow(resultSet));
            }
        } catch (SQLException e) {
            throw new RuntimeException("No se pudo leer el siguiente registro pendiente", e);
        }
    }

    @Override
    public void updateStatus(int id, TaskStatus status) {
        try (PreparedStatement statement = connectionProvider.currentConnection().prepareStatement(UPDATE_STATUS)) {
            statement.setString(1, status.lowercase());
            statement.setInt(2, id);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("No se pudo actualizar el estado del input " + id, e);
        }
    }

    private InputTask mapRow(ResultSet resultSet) throws SQLException {
        return new InputTask(resultSet.getInt("id"), resultSet.getString("description"));
    }
}