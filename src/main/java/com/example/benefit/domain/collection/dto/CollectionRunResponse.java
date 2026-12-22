package com.example.benefit.domain.collection.dto;

import com.example.benefit.domain.collection.entity.RunStatus;

public record CollectionRunResponse(String runId, RunStatus status) {
}
