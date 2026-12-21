package com.example.benefit.inquiry;

import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.inquiry.dto.Inquiry;
import com.example.benefit.inquiry.dto.InquiryCreateRequest;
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
    private static final Sort ORDER = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final InquiryRepository repository;

    public InquiryServiceImpl(InquiryRepository repository) {
        this.repository = repository;
    }

    @Override
    public Inquiry create(Long memberId, InquiryCreateRequest request) {
        InquiryEntity saved = repository.save(InquiryEntity.create(
                memberId, InquiryCategory.from(request.category()), request.title().trim(), request.content()));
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

    private static Inquiry toDto(InquiryEntity e) {
        return new Inquiry(
                e.getId(),
                e.getCategory(),
                e.getCategory().label(),
                e.getTitle(),
                e.getContent(),
                e.getStatus(),
                e.getAnswer(),
                KstTime.of(e.getAnsweredAt()),
                KstTime.of(e.getCreatedAt()));
    }
}
