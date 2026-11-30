package com.example.application;

import com.example.domain.ProcessResult;

public interface ResultRepository {
    void save(ProcessResult processedResult);
}
