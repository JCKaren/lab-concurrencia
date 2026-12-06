package com.example.application.port;

import java.util.function.Supplier;

public interface TransactionManager {
    <T> T inTransaction(Supplier<T> work);
}
