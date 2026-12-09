package com.example.infrastructure.file;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LockedFileLogWriterTest {
    @TempDir
    Path tempDirectory;

    @Test
    void appendsCompleteLinesWhenThreadsWriteConcurrently() throws Exception {
        int threadCount = 6;
        int linesPerThread = 20;
        Path logPath = tempDirectory.resolve("logs/worker.log");
        LockedFileLogWriter logWriter = new LockedFileLogWriter(logPath);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> writers = new ArrayList<>();
        Set<String> expectedLines = new HashSet<>();

        for (int worker = 0; worker < threadCount; worker++) {
            int workerId = worker;
            for (int line = 0; line < linesPerThread; line++) {
                expectedLines.add("worker=" + workerId + " line=" + line);
            }
            writers.add(executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start concurrent writes");
                }
                for (int line = 0; line < linesPerThread; line++) {
                    logWriter.append("worker=" + workerId + " line=" + line);
                }
                return null;
            }));
        }

        try {
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> writer : writers) {
                writer.get(15, TimeUnit.SECONDS);
            }
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(15, TimeUnit.SECONDS));
        }

        List<String> actualLines = Files.readAllLines(logPath);
        assertEquals(threadCount * linesPerThread, actualLines.size());
        assertEquals(expectedLines, new HashSet<>(actualLines));
    }
}
