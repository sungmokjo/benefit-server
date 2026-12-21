package com.example.benefit.notice;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * 공지사항 리포지토리.
 */
public interface NoticeRepository extends JpaRepository<NoticeEntity, Long> {

    /** 게시 시각이 지난 공지 목록(정렬은 Pageable). */
    Page<NoticeEntity> findByPublishedAtLessThanEqual(OffsetDateTime now, Pageable pageable);

    /** 게시된 공지 단건. */
    Optional<NoticeEntity> findByIdAndPublishedAtLessThanEqual(Long id, OffsetDateTime now);
}
