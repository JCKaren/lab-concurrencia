package com.example.infrastructure.persistence;

import java.sql.Connection;

public class ConnectionProviderImpl implements ConnectionProvider {

    private final ThreadLocal<Connection> connectionThreadLocal = new ThreadLocal<>();

    @Override
    public Connection currentConnection() {
        Connection connection = connectionThreadLocal.get();
        if (connection == null) {
            throw new IllegalStateException("No hay una conexión asociada al hilo actual");
        }
        return connection;
    }

    void bind(Connection connection){
        if(connectionThreadLocal.get() != null){
            throw new IllegalStateException("Ya hay una conexión asociada al hilo actual");
        }
        connectionThreadLocal.set(connection);
    }
    
    void unbind(){
        connectionThreadLocal.remove();
    }
}
