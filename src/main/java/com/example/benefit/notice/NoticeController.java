package com.example.benefit.notice;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.web.BrowserCache;
import com.example.benefit.notice.dto.NoticeDetail;
import com.example.benefit.notice.dto.NoticeSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 공지사항 API (S15, 공개) / 담당: 이다원.
 * API-120 GET /api/v1/notices, API-121 GET /api/v1/notices/{noticeId}.
 */
@RestController
@RequestMapping("/api/v1/notices")
public class NoticeController {

    private final NoticeService noticeService;

    public NoticeController(NoticeService noticeService) {
        this.noticeService = noticeService;
    }

    /** API-120: 공지사항 목록. page는 0부터, size 기본 20·최대 50. */
    @BrowserCache(seconds = 60)
    @GetMapping
    public ApiResponse<List<NoticeSummary>> list(@RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        NoticeService.NoticePage result = noticeService.list(page, size);
        return ApiResponse.of(result.items(), result.meta());
    }

    /** API-121: 공지사항 상세. */
    @BrowserCache(seconds = 60)
    @GetMapping("/{noticeId}")
    public ApiResponse<NoticeDetail> get(@PathVariable Long noticeId) {
        return ApiResponse.of(noticeService.get(noticeId));
    }
}
