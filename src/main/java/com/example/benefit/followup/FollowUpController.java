package com.example.benefit.followup;

import com.example.benefit.common.response.ApiResponse;
import com.example.benefit.common.security.CurrentMember;
import com.example.benefit.followup.dto.FollowUpAnswerRequest;
import com.example.benefit.followup.dto.FollowUpAnswerResponse;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 판정 보완 질문 API — ONB-04 (2단계) / 담당: 박정혁.
 * API-020 GET, API-021 POST (/api/v1/me/follow-up-questions).
 */
@RestController
@RequestMapping("/api/v1/me/follow-up-questions")
public class FollowUpController {

    private final FollowUpService followUpService;

    public FollowUpController(FollowUpService followUpService) {
        this.followUpService = followUpService;
    }

    /** API-020: 보완 질문 조회. 답이 필요한 정책마다 한 건씩 주므로 같은 질문(questionId)이 여러 번 나올 수 있다. */
    @GetMapping
    public ApiResponse<FollowUpQuestionsResponse> list() {
        return ApiResponse.of(followUpService.list(CurrentMember.id()));
    }

    /** API-021: 보완 질문 응답(재판정 비동기 202). */
    @PostMapping("/{questionId}/answers")
    public ResponseEntity<ApiResponse<FollowUpAnswerResponse>> answer(
            @PathVariable String questionId,
            @Valid @RequestBody FollowUpAnswerRequest request) {
        FollowUpAnswerResponse body = followUpService.answer(CurrentMember.id(), questionId, request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.of(body));
    }
}
