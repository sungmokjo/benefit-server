package com.example.benefit.domain.document.dto;

import jakarta.validation.constraints.NotNull;

public record DocumentCheckRequest(@NotNull Boolean checked) {
}
