package com.example.infrastructure.persistence;

public class UnrestrictedTransactionGate implements TransactionGate {
    @Override
    public void acquire() {
    }

    @Override
    public void release() {
    }
}
