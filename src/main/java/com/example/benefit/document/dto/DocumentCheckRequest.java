package com.example.benefit.document.dto;

import jakarta.validation.constraints.NotNull;

public record DocumentCheckRequest(@NotNull Boolean checked) {
}
