package com.example.benefit.notice;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.notice.dto.NoticeDetail;
import com.example.benefit.notice.dto.NoticeSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link NoticeService} JPA 구현체.
 */
@Service
@Transactional(readOnly = true)
public class NoticeServiceImpl implements NoticeService {

    private static final int MAX_SIZE = 50;
    private static final Sort ORDER = Sort.by(Sort.Order.desc("pinned"), Sort.Order.desc("publishedAt"), Sort.Order.desc("id"));

    private final NoticeRepository repository;

    public NoticeServiceImpl(NoticeRepository repository) {
        this.repository = repository;
    }

    @Override
    public NoticePage list(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        Page<NoticeEntity> result = repository.findByPublishedAtLessThanEqual(
                KstTime.now(), PageRequest.of(safePage, safeSize, ORDER));
        return new NoticePage(
                result.getContent().stream().map(NoticeServiceImpl::toSummary).toList(),
                PageMeta.of(safePage, safeSize, result.getTotalElements()));
    }

    @Override
    public NoticeDetail get(Long noticeId) {
        NoticeEntity e = repository.findByIdAndPublishedAtLessThanEqual(noticeId, KstTime.now())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        return new NoticeDetail(e.getId(), e.getTitle(), e.getContent(), e.isPinned(),
                KstTime.of(e.getPublishedAt()), KstTime.of(e.getUpdatedAt()));
    }

    private static NoticeSummary toSummary(NoticeEntity e) {
        return new NoticeSummary(e.getId(), e.getTitle(), e.isPinned(), KstTime.of(e.getPublishedAt()));
    }
}
