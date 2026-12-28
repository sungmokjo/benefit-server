package com.example.benefit.faq;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.web.BrowserCache;
import com.example.benefit.faq.dto.Faq;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * FAQ API (S16, 공개) / 담당: 이다원.
 * API-123 GET /api/v1/faqs?category={분류}.
 */
@RestController
@RequestMapping("/api/v1/faqs")
public class FaqController {

    private final FaqService faqService;

    public FaqController(FaqService faqService) {
        this.faqService = faqService;
    }

    /** API-123: FAQ 목록. category를 빼면 전체(분류·순서대로). */
    @BrowserCache(seconds = 60)
    @GetMapping
    public ApiResponse<List<Faq>> list(@RequestParam(required = false) String category) {
        FaqCategory parsed = (category == null || category.isBlank()) ? null : FaqCategory.from(category);
        return ApiResponse.of(faqService.list(parsed));
    }
}
