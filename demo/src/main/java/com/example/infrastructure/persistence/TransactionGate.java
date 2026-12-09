package com.example.infrastructure.persistence;

public interface TransactionGate {
    void acquire();

    void release();
}
