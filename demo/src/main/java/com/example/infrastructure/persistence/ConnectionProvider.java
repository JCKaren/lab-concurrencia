package com.example.infrastructure.persistence;

import java.sql.Connection;

public interface ConnectionProvider {
    
    Connection currentConnection();
}
