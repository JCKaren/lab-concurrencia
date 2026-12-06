package com.example.application.port;
import com.example.domain.InputTask;

public interface TaskProcessor {
    String process(InputTask task);
}
