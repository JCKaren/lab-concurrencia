package com.example.application;

import com.example.application.port.LogWriter;
import com.example.application.port.TaskProcessor;
import com.example.application.port.TransactionManager;
import com.example.application.repository.InputRepository;
import com.example.application.repository.ResultRepository;
import com.example.application.processor.UpperCaseProcessor;
import com.example.domain.InputTask;
import com.example.domain.ProcessResult;
import com.example.domain.TaskStatus;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcessTaskUseCaseTest {
    @Test
    void processesPendingTaskAndStoresResultAndLog() {
        InputTask task = new InputTask(12, "hello task");
        InMemoryInputRepository inputRepository = new InMemoryInputRepository(List.of(task));
        InMemoryResultRepository resultRepository = new InMemoryResultRepository();
        List<String> logs = new ArrayList<>();
        ProcessTaskUseCase useCase = createUseCase(inputRepository, resultRepository, logs::add);

        assertTrue(useCase.processNext());
        assertFalse(useCase.processNext());

        assertEquals(List.of(TaskStatus.IN_PROCESS, TaskStatus.PROCESSED), inputRepository.statusHistory(12));
        assertEquals(List.of(new ProcessResult(12, "worker-test", "HELLO TASK")), resultRepository.results());
        assertEquals(List.of("result=1 input=12 worker=worker-test"), logs);
    }

    @Test
    void returnsFalseWhenNoPendingTaskExists() {
        InMemoryInputRepository inputRepository = new InMemoryInputRepository(List.of());
        InMemoryResultRepository resultRepository = new InMemoryResultRepository();
        List<String> logs = new ArrayList<>();
        ProcessTaskUseCase useCase = createUseCase(inputRepository, resultRepository, logs::add);

        assertFalse(useCase.processNext());

        assertTrue(resultRepository.results().isEmpty());
        assertTrue(logs.isEmpty());
    }

    private ProcessTaskUseCase createUseCase(
            InMemoryInputRepository inputRepository,
            InMemoryResultRepository resultRepository,
            LogWriter logWriter
    ) {
        TaskProcessor processor = new UpperCaseProcessor();
        TransactionManager transactionManager = new DirectTransactionManager();
        return new ProcessTaskUseCase(
                transactionManager,
                inputRepository,
                resultRepository,
                processor,
                logWriter,
                "worker-test"
        );
    }

    private static final class DirectTransactionManager implements TransactionManager {
        @Override
        public <T> T inTransaction(Supplier<T> work) {
            return work.get();
        }
    }

    private static final class InMemoryInputRepository implements InputRepository {
        private final Map<Integer, InputTask> tasks = new LinkedHashMap<>();
        private final Map<Integer, TaskStatus> statuses = new LinkedHashMap<>();
        private final Map<Integer, List<TaskStatus>> history = new LinkedHashMap<>();

        private InMemoryInputRepository(List<InputTask> initialTasks) {
            for (InputTask task : initialTasks) {
                tasks.put(task.id(), task);
                statuses.put(task.id(), TaskStatus.PENDING);
                history.put(task.id(), new ArrayList<>());
            }
        }

        @Override
        public Optional<InputTask> findNextPending() {
            return tasks.values().stream()
                    .filter(task -> statuses.get(task.id()) == TaskStatus.PENDING)
                    .findFirst();
        }

        @Override
        public void updateStatus(int id, TaskStatus status) {
            if (!tasks.containsKey(id)) {
                throw new IllegalArgumentException("Unknown input id: " + id);
            }
            statuses.put(id, status);
            history.get(id).add(status);
        }

        private List<TaskStatus> statusHistory(int id) {
            return List.copyOf(history.get(id));
        }
    }

    private static final class InMemoryResultRepository implements ResultRepository {
        private final List<ProcessResult> results = new ArrayList<>();

        @Override
        public int save(ProcessResult result) {
            results.add(result);
            return results.size();
        }

        private List<ProcessResult> results() {
            return List.copyOf(results);
        }
    }
}
