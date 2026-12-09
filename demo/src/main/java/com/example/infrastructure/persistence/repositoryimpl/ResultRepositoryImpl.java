package com.example.infrastructure.persistence.repositoryimpl;

import com.example.application.repository.ResultRepository;
import com.example.domain.ProcessResult;
import com.example.infrastructure.persistence.ConnectionProvider;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class ResultRepositoryImpl implements ResultRepository {

    private static final String INSERT_RESULT = """
            INSERT INTO result (input_id, worker_identifier, result)
            VALUES (?, ?, ?)
            RETURNING id
            """;

    private final ConnectionProvider connectionProvider;

    public ResultRepositoryImpl(ConnectionProvider connectionProvider) {
        this.connectionProvider = connectionProvider;
    }

    @Override
    public int save(ProcessResult result) {
        try (PreparedStatement statement = connectionProvider.currentConnection().prepareStatement(INSERT_RESULT)) {
            statement.setInt(1, result.inputId());
            statement.setString(2, result.workerId());
            statement.setString(3, result.result());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SQLException("La inserción no devolvió el id generado");
                }
                return resultSet.getInt("id");
            }
        } catch (SQLException e) {
            throw new RuntimeException("No se pudo guardar el resultado del input " + result.inputId(), e);
        }
    }  
}
