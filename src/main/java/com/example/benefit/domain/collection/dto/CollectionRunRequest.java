package com.example.benefit.domain.collection.dto;

import com.example.benefit.domain.collection.entity.RunMode;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** API-083 요청. INCREMENTAL인데 since가 없으면 마지막 성공 수집일부터. */
public record CollectionRunRequest(@NotNull RunMode mode, LocalDate since) {
}
