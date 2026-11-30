package com.example.application;
import java.util.Optional;
import com.example.domain.InputTask;

public interface InputRepository {
    Optional<InputTask> claimNextPendingTask();
}
