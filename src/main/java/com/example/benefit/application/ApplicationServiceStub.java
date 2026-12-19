package com.example.benefit.application;

import com.example.benefit.application.dto.ApplicationCreateRequest;
import com.example.benefit.application.dto.ApplicationResponse;
import com.example.benefit.application.dto.ApplicationUpdateRequest;
import com.example.benefit.common.enums.ApplicationStatus;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * {@link ApplicationService} 스텁. 영속화 전까지 계약 확인용 예시 데이터.
 */
@Service
public class ApplicationServiceStub implements ApplicationService {

    @Override
    public List<ApplicationResponse> list(Long memberId, int page, int size) {
        // TODO: 회원 신청 이력 조회(페이지)
        return List.of();
    }

    @Override
    public long count(Long memberId) {
        return 0;
    }

    @Override
    public ApplicationResponse create(Long memberId, ApplicationCreateRequest request) {
        // TODO: 신청 이력 저장
        ApplicationStatus status = request.status() != null ? request.status() : ApplicationStatus.PREPARING;
        OffsetDateTime now = OffsetDateTime.now();
        return new ApplicationResponse(
                1L, request.policyId(), null, status, status.label(),
                request.appliedAt(), request.memo(), now, now);
    }

    @Override
    public ApplicationResponse update(Long memberId, Long applicationId, ApplicationUpdateRequest request) {
        // TODO: 소유 검증 후 보낸 필드만 수정
        ApplicationStatus status = request.status() != null ? request.status() : ApplicationStatus.PREPARING;
        return new ApplicationResponse(
                applicationId, null, null, status, status.label(),
                request.appliedAt(), request.memo(), null, OffsetDateTime.now());
    }

    @Override
    public void delete(Long memberId, Long applicationId) {
        // TODO: 소유 검증 후 삭제(멱등)
    }
}
