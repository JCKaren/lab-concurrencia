package com.example.application.processor;

import com.example.application.port.TaskProcessor;
import com.example.domain.InputTask;

import java.util.Locale;

public class UpperCaseProcessor implements TaskProcessor {
    @Override
    public String process(InputTask task) {
        return task.description().toUpperCase(Locale.ROOT);
    }
}
