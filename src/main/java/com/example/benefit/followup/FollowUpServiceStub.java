package com.example.benefit.followup;

import com.example.benefit.followup.dto.FollowUpAnswerRequest;
import com.example.benefit.followup.dto.FollowUpAnswerResponse;
import com.example.benefit.followup.dto.FollowUpQuestionsResponse;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * {@link FollowUpService} 스텁. 판정 엔진(ELG-01) 연동 전까지 계약 확인용.
 */
@Service
public class FollowUpServiceStub implements FollowUpService {

    @Override
    public FollowUpQuestionsResponse list(Long memberId) {
        // TODO: 판정 결과 UNKNOWN 조건에서 보완 질문 생성·조회(30일 재질문 제외 ONB-04)
        return new FollowUpQuestionsResponse(List.of());
    }

    @Override
    public FollowUpAnswerResponse answer(Long memberId, String questionId, FollowUpAnswerRequest request) {
        // TODO: 응답 저장(UNKNOWN/DECLINED 포함) 후 해당 조건 재평가 작업 생성
        String jobId = "elg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return new FollowUpAnswerResponse(questionId, jobId);
    }
}
