package com.example.application.repository;

import com.example.domain.ProcessResult;

public interface ResultRepository {
    int save(ProcessResult processedResult);
}
