package com.example.benefit.inquiry;

import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.inquiry.dto.Inquiry;
import com.example.benefit.inquiry.dto.InquiryCreateRequest;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link InquiryService} JPA 구현체.
 */
@Service
@Transactional
public class InquiryServiceImpl implements InquiryService {

    private static final int MAX_SIZE = 50;
    /** 회원 한 명이 답변을 기다릴 수 있는 문의 수. */
    static final int MAX_WAITING = 20;
    private static final Sort ORDER = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final InquiryRepository repository;
    private final ApplicationEventPublisher eventPublisher;

    public InquiryServiceImpl(InquiryRepository repository, ApplicationEventPublisher eventPublisher) {
        this.repository = repository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Inquiry create(Long memberId, InquiryCreateRequest request) {
        if (repository.countByMemberIdAndStatus(memberId, InquiryStatus.RECEIVED) >= MAX_WAITING) {
            throw new ApiException(ErrorCode.INQUIRY_LIMIT_EXCEEDED);
        }
        String replyEmail = request.replyEmail() == null || request.replyEmail().isBlank()
                ? null : request.replyEmail().strip();
        InquiryEntity saved = repository.save(InquiryEntity.create(
                memberId, InquiryCategory.from(request.category()), request.title().trim(), request.content(),
                replyEmail));
        return toDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public InquiryPage list(Long memberId, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        Page<InquiryEntity> result = repository.findByMemberId(memberId, PageRequest.of(safePage, safeSize, ORDER));
        return new InquiryPage(
                result.getContent().stream().map(InquiryServiceImpl::toDto).toList(),
                PageMeta.of(safePage, safeSize, result.getTotalElements()));
    }

    @Override
    @Transactional(readOnly = true)
    public InquiryPage adminList(InquiryStatus status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        PageRequest pageable = PageRequest.of(safePage, safeSize, ORDER);
        Page<InquiryEntity> result = status == null
                ? repository.findAll(pageable)
                : repository.findByStatus(status, pageable);
        return new InquiryPage(
                result.getContent().stream().map(InquiryServiceImpl::toDto).toList(),
                PageMeta.of(safePage, safeSize, result.getTotalElements()));
    }

    @Override
    public Inquiry answer(Long inquiryId, String answer) {
        InquiryEntity entity = repository.findById(inquiryId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        boolean firstAnswer = entity.getStatus() == InquiryStatus.RECEIVED;
        entity.answer(answer.trim());
        if (firstAnswer) {
            eventPublisher.publishEvent(new InquiryAnsweredEvent(entity.getMemberId(), entity.getId(), entity.getTitle()));
        }
        return toDto(entity);
    }

    private static Inquiry toDto(InquiryEntity e) {
        return new Inquiry(
                e.getId(),
                e.getCategory(),
                e.getCategory().label(),
                e.getTitle(),
                e.getContent(),
                e.getReplyEmail(),
                e.getStatus(),
                e.getAnswer(),
                KstTime.of(e.getAnsweredAt()),
                KstTime.of(e.getCreatedAt()));
    }
}
