package com.example.domain;

public enum TaskStatus {
    PENDING,
    IN_PROCESS,
    PROCESSED;

    public String lowercase() {
        return name().toLowerCase();
    }
}
