package com.example.benefit.domain.referencevalue.dto;

import com.example.benefit.domain.referencevalue.entity.ReferenceStatus;

public record ReferenceValueCreateResponse(Long referenceId, ReferenceStatus status) {
}
