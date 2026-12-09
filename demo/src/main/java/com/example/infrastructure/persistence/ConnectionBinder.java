package com.example.infrastructure.persistence;

import java.sql.Connection;

public interface ConnectionBinder {
    void bind(Connection connection);

    void unbind();
}
