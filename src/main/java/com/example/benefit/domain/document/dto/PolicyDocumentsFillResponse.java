package com.example.benefit.domain.document.dto;

/**
 * 정책 서류 목록을 한꺼번에 채운 결과.
 *
 * @param policies     확인한 정책 수
 * @param filled       목록을 새로 만들거나 바꾼 정책 수. 바뀐 것이 없으면 0
 * @param operatorKept 운영자가 저장한 목록이라 그대로 둔 정책 수
 */
public record PolicyDocumentsFillResponse(int policies, int filled, int operatorKept) {
}
