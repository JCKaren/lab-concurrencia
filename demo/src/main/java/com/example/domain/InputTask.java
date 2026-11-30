package com.example.domain;

public record InputTask (int id, String description) {
    public InputTask {
        if (id <= 0) {
            throw new IllegalArgumentException("El id debe ser positivo");
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("La descripción no puede estar vacía");
        }
    }
}
