package com.example.benefit.faq;

import com.example.benefit.faq.dto.Faq;

import java.util.List;

/**
 * FAQ 서비스 계약.
 */
public interface FaqService {

    /** API-123: FAQ 목록. category가 null이면 전체. */
    List<Faq> list(FaqCategory category);
}
