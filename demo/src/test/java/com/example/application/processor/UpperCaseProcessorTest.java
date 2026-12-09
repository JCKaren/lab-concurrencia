package com.example.application.processor;

import com.example.domain.InputTask;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UpperCaseProcessorTest {
    private final UpperCaseProcessor processor = new UpperCaseProcessor();

    @Test
    void convertsDescriptionToUppercase() {
        String result = processor.process(new InputTask(1, "Tarea número 42"));

        assertEquals("TAREA NÚMERO 42", result);
    }
}
