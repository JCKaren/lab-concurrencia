package com.example.domain;

public record ProcessResult (int inputId, String workerId, String result) {
    public ProcessResult {
        if (inputId <= 0) {
            throw new IllegalArgumentException("El id de entrada debe ser positivo");
        }
        if (workerId == null || workerId.isBlank()) {
            throw new IllegalArgumentException("El id del trabajador no puede estar vacío");
        }
        if (result == null || result.isBlank()) {
            throw new IllegalArgumentException("El resultado no puede estar vacío");
        }
    }
}
