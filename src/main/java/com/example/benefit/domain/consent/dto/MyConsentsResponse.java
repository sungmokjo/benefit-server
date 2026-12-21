package com.example.benefit.domain.consent.dto;

import java.util.List;

/** API-011 내 동의 현황. */
public record MyConsentsResponse(List<ConsentState> consents, boolean reconsentRequired, List<String> disabledFields) {
}
