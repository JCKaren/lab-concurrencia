package com.example.infrastructure.persistence;

import java.util.concurrent.Semaphore;

public class SemaphoreTransactionGate implements TransactionGate {
    private final Semaphore semaphore;

    public SemaphoreTransactionGate(Semaphore semaphore) {
        this.semaphore = semaphore;
    }

    @Override
    public void acquire() {
        try {
            semaphore.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Hilo interrumpido al esperar permiso para transaccionar", e);
        }
    }

    @Override
    public void release() {
        semaphore.release();
    }
}
