package com.example.benefit.domain.faq.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.response.PageResult;
import com.example.benefit.domain.faq.dto.AdminFaqCreateRequest;
import com.example.benefit.domain.faq.dto.AdminFaqItem;
import com.example.benefit.domain.faq.dto.AdminFaqOrderRequest;
import com.example.benefit.domain.faq.dto.AdminFaqUpdateRequest;
import com.example.benefit.domain.faq.service.FaqAdminService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "운영자 - FAQ", description = "자주 묻는 질문 등록·수정·삭제·순서 변경")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/faqs")
public class AdminFaqController {

    private final FaqAdminService faqAdminService;

    /**
     * API-140 FAQ 목록 (운영자 EDITOR, MANAGER). 화면에 보이는 순. 숨긴 것도 준다
     *
     * @param page 0부터
     * @param size 50까지
     */
    @GetMapping
    public ApiResponse<List<AdminFaqItem>> list(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        PageResult<AdminFaqItem> result = faqAdminService.list(page, size);
        return ApiResponse.of(result.items(), result.meta());
    }

    /** API-141 FAQ 등록 (운영자 EDITOR) */
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ApiResponse<AdminFaqItem> create(@Valid @RequestBody AdminFaqCreateRequest request, Principal operator) {
        return ApiResponse.of(faqAdminService.create(request, operator.getName()));
    }

    /** API-142 FAQ 수정 (운영자 EDITOR). 다른 운영자가 먼저 고쳤으면 409 VERSION_CONFLICT */
    @PutMapping("/{faqId}")
    public ApiResponse<AdminFaqItem> update(@PathVariable Long faqId, @Valid @RequestBody AdminFaqUpdateRequest request,
                                            Principal operator) {
        return ApiResponse.of(faqAdminService.update(faqId, request, operator.getName()));
    }

    /** API-143 FAQ 삭제 (운영자 EDITOR) */
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/{faqId}")
    public void delete(@PathVariable Long faqId, Principal operator) {
        faqAdminService.delete(faqId, operator.getName());
    }

    /** API-144 FAQ 순서 변경 (운영자 EDITOR). 모든 FAQ를 순서대로 보낸다. 그 사이 FAQ가 늘거나 줄었으면 409 VERSION_CONFLICT */
    @PutMapping("/order")
    public ApiResponse<List<AdminFaqItem>> reorder(@Valid @RequestBody AdminFaqOrderRequest request, Principal operator) {
        return ApiResponse.of(faqAdminService.reorder(request.faqIds(), operator.getName()));
    }
}
