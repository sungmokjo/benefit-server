package com.example.benefit.domain.notice.controller;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.response.PageResult;
import com.example.benefit.domain.notice.dto.AdminNoticeCreateRequest;
import com.example.benefit.domain.notice.dto.AdminNoticeDetail;
import com.example.benefit.domain.notice.dto.AdminNoticePinRequest;
import com.example.benefit.domain.notice.dto.AdminNoticeSaveResponse;
import com.example.benefit.domain.notice.dto.AdminNoticeStatusRequest;
import com.example.benefit.domain.notice.dto.AdminNoticeSummary;
import com.example.benefit.domain.notice.dto.AdminNoticeUpdateRequest;
import com.example.benefit.domain.notice.entity.NoticeCategory;
import com.example.benefit.domain.notice.entity.NoticeStatus;
import com.example.benefit.domain.notice.service.NoticeAdminService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "운영자 - 공지", description = "공지 등록·수정·예약·상단 고정·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/notices")
public class AdminNoticeController {

    private final NoticeAdminService noticeAdminService;

    /**
     * API-131 공지 목록 (운영자 EDITOR, MANAGER). 최근에 등록한 순
     *
     * @param status 상태. 빼면 전체
     * @param category 분류. 빼면 전체
     * @param pinned 상단 고정 여부. 빼면 전체
     * @param keyword 제목에 들어 있는 말
     * @param page 0부터
     * @param size 50까지
     */
    @GetMapping
    public ApiResponse<List<AdminNoticeSummary>> list(
            @RequestParam(required = false) NoticeStatus status,
            @RequestParam(required = false) NoticeCategory category,
            @RequestParam(required = false) Boolean pinned,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageResult<AdminNoticeSummary> result = noticeAdminService.list(status, category, pinned, keyword, page, size);
        return ApiResponse.of(result.items(), result.meta());
    }

    /** API-132 공지 상세 (운영자 EDITOR, MANAGER) */
    @GetMapping("/{noticeId}")
    public ApiResponse<AdminNoticeDetail> get(@PathVariable Long noticeId) {
        return ApiResponse.of(noticeAdminService.get(noticeId));
    }

    /**
     * API-133 공지 등록 (운영자 EDITOR)
     *
     * @param idempotencyKey 중복 등록을 막는 값(100자까지). 같은 값으로 다시 보내면 처음 등록한 공지를 돌려준다
     */
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ApiResponse<AdminNoticeSaveResponse> create(
            @Valid @RequestBody AdminNoticeCreateRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            Principal operator) {
        return ApiResponse.of(noticeAdminService.create(request, idempotencyKey, operator.getName()));
    }

    /** API-134 공지 수정 (운영자 EDITOR). 다른 운영자가 먼저 고쳤으면 409 VERSION_CONFLICT */
    @PutMapping("/{noticeId}")
    public ApiResponse<AdminNoticeSaveResponse> update(@PathVariable Long noticeId,
                                                       @Valid @RequestBody AdminNoticeUpdateRequest request,
                                                       Principal operator) {
        return ApiResponse.of(noticeAdminService.update(noticeId, request, operator.getName()));
    }

    /**
     * API-135 공지 상태 변경 (운영자 EDITOR). 임시 저장→예약·게시, 예약→임시 저장·게시, 게시→숨김, 숨김→게시만 되고
     * 그 밖은 409 INVALID_STATUS_TRANSITION
     */
    @PatchMapping("/{noticeId}/status")
    public ApiResponse<AdminNoticeSaveResponse> changeStatus(@PathVariable Long noticeId,
                                                             @Valid @RequestBody AdminNoticeStatusRequest request,
                                                             Principal operator) {
        return ApiResponse.of(noticeAdminService.changeStatus(noticeId, request, operator.getName()));
    }

    /** API-136 공지 상단 고정 (운영자 EDITOR). 3개까지이고 넘으면 409 PIN_LIMIT_EXCEEDED */
    @PatchMapping("/{noticeId}/pin")
    public ApiResponse<AdminNoticeSaveResponse> pin(@PathVariable Long noticeId,
                                                    @Valid @RequestBody AdminNoticePinRequest request,
                                                    Principal operator) {
        return ApiResponse.of(noticeAdminService.pin(noticeId, request, operator.getName()));
    }

    /** API-137 공지 삭제 (운영자 EDITOR). 회원·운영자 화면에서 바로 사라진다 */
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/{noticeId}")
    public void delete(@PathVariable Long noticeId, Principal operator) {
        noticeAdminService.delete(noticeId, operator.getName());
    }
}
