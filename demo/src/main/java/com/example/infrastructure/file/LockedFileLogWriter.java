package com.example.infrastructure.file;

import com.example.application.port.LogWriter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.locks.ReentrantLock;

public class LockedFileLogWriter implements LogWriter {
    private final Path filePath;
    private final ReentrantLock threadLock = new ReentrantLock();

    public LockedFileLogWriter(Path filePath) {
        this.filePath = filePath;
    }

    @Override
    public void append(String line) {
        threadLock.lock();
        try {
            Path parent = filePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }

            try (FileChannel channel = FileChannel.open(
                    filePath,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE
            )) {
                FileLock fileLock = channel.lock();
                try {
                    channel.position(channel.size());
                    ByteBuffer buffer = StandardCharsets.UTF_8.encode(line + System.lineSeparator());
                    while (buffer.hasRemaining()) {
                        channel.write(buffer);
                    }
                    channel.force(true);
                } finally {
                    fileLock.release();
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo escribir en el archivo de log " + filePath, e);
        } finally {
            threadLock.unlock();
        }
    }
}
