package com.example.application;

import com.example.application.port.TaskProcessor;
import com.example.application.port.TransactionManager;
import com.example.application.repository.InputRepository;
import com.example.application.repository.ResultRepository;
import com.example.domain.InputTask;
import com.example.domain.ProcessResult;
import com.example.domain.TaskStatus;
import com.example.application.port.LogWriter;

import java.util.Optional;

public class ProcessTaskUseCase {
    private final TransactionManager transactionManager;
    private final InputRepository inputRepository;
    private final ResultRepository resultRepository;
    private final TaskProcessor taskProcessor;
    private final LogWriter logWriter;
    private final String workerId;

    public ProcessTaskUseCase(TransactionManager transactionManager, InputRepository inputRepository,
                              ResultRepository resultRepository, TaskProcessor taskProcessor,
                              LogWriter logWriter, String workerId) {
        this.transactionManager = transactionManager;
        this.inputRepository = inputRepository;
        this.resultRepository = resultRepository;
        this.taskProcessor = taskProcessor;
        this.logWriter = logWriter;
        this.workerId = workerId;
    }

    public boolean processNext() {
        Optional<InputTask> claimed = claimNextTask();
        if (claimed.isEmpty()) {
            return false;
        }
        InputTask task = claimed.get();

        String output = taskProcessor.process(task);

        int resultId = saveResult(task, output);
        logWriter.append("result=%d input=%d worker=%s".formatted(resultId, task.id(), workerId));
        return true;
    }

    private Optional<InputTask> claimNextTask() {
        return transactionManager.inTransaction(() -> {
            Optional<InputTask> task = inputRepository.findNextPending();
            task.ifPresent(t -> inputRepository.updateStatus(t.id(), TaskStatus.IN_PROCESS));
            return task;
        });
    }

    private int saveResult(InputTask task, String output) {
        return transactionManager.inTransaction(() -> {
            int resultId = resultRepository.save(new ProcessResult(task.id(), workerId, output));
            inputRepository.updateStatus(task.id(), TaskStatus.PROCESSED);
            return resultId;
        });
    }
}
