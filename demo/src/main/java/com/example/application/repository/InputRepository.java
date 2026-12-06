package com.example.application.repository;

import com.example.domain.InputTask;
import com.example.domain.TaskStatus;

import java.util.Optional;

public interface InputRepository {
    Optional<InputTask> lockNextPending();

    void updateStatus(int id, TaskStatus status);
}
