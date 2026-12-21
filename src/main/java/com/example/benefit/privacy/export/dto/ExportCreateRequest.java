package com.example.benefit.privacy.export.dto;

import com.example.benefit.privacy.export.ExportFormat;
import jakarta.validation.constraints.NotNull;

/** API-023 내보내기 요청. format: JSON / CSV */
public record ExportCreateRequest(@NotNull ExportFormat format) {
}
