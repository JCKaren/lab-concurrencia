package com.example.application.repository;

import com.example.domain.InputTask;
import com.example.domain.TaskStatus;

import java.util.Optional;

public interface InputRepository {
    Optional<InputTask> findNextPending();

    void updateStatus(int id, TaskStatus status);
}
