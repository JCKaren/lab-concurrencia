package com.example.infrastructure.file;

import com.example.application.port.LogWriter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public class UnlockedFileLogWriter implements LogWriter {
    private final Path filePath;

    public UnlockedFileLogWriter(Path filePath) {
        this.filePath = filePath;
    }

    @Override
    public void append(String line) {
        try {
            Path parent = filePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(
                    filePath,
                    line + System.lineSeparator(),
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.APPEND
            );
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo escribir en el archivo de log " + filePath, e);
        }
    }
}
