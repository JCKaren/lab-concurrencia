package com.example.domain;

public enum TaskStatus {
    PENDING,
    IN_PROGRESS,
    PROCESSED;

    public String dbValue() {
        return name().toLowerCase();
    }
}
