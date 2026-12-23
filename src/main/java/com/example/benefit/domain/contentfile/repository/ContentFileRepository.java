package com.example.benefit.domain.contentfile.repository;

import com.example.benefit.domain.contentfile.entity.ContentFile;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 파일을 쓰는 곳은 공지 첨부와 배너 이미지다. 소프트 삭제한 공지도 첨부 연결은 그대로 갖고 있다. */
public interface ContentFileRepository extends JpaRepository<ContentFile, Long> {

    /** 연결하거나 지우는 동안 잠가, 지우는 중인 파일이 연결되지 않게 한다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM ContentFile f WHERE f.id IN :ids ORDER BY f.id")
    List<ContentFile> findAllForUpdate(@Param("ids") Collection<Long> ids);

    /** 지우지 않은 공지나 배너에서 쓰는 파일인지. */
    @Query("""
            SELECT COUNT(f) FROM ContentFile f
             WHERE f.id = :id
               AND (EXISTS (SELECT 1 FROM AdminNotice n JOIN n.attachmentIds a
                             WHERE a = f.id AND n.deletedAt IS NULL)
                    OR EXISTS (SELECT 1 FROM AdminBanner b WHERE b.imageFileId = f.id))
            """)
    long countInUse(@Param("id") Long id);

    default boolean isInUse(Long id) {
        return countInUse(id) > 0;
    }

    /** 지금 누구나 볼 수 있는 공지나 배너에 연결된 파일인지. 조건은 공개 API(API-121·122)와 같다. */
    @Query("""
            SELECT COUNT(f) FROM ContentFile f
             WHERE f.id = :id
               AND (EXISTS (SELECT 1 FROM AdminNotice n JOIN n.attachmentIds a
                             WHERE a = f.id AND n.publishedAt <= :now)
                    OR EXISTS (SELECT 1 FROM AdminBanner b
                                WHERE b.imageFileId = f.id AND b.visible = TRUE
                                  AND (b.startsAt IS NULL OR b.startsAt <= :now)
                                  AND (b.endsAt IS NULL OR b.endsAt > :now)))
            """)
    long countPublic(@Param("id") Long id, @Param("now") OffsetDateTime now);

    default boolean isPublic(Long id, OffsetDateTime now) {
        return countPublic(id, now) > 0;
    }

    /** 그 시각부터 지금까지 어디에도(삭제한 공지에도) 연결되지 않은 파일. */
    @Query("""
            SELECT f.id FROM ContentFile f
             WHERE f.unlinkedAt <= :before
               AND NOT EXISTS (SELECT 1 FROM AdminNotice n JOIN n.attachmentIds a WHERE a = f.id)
               AND NOT EXISTS (SELECT 1 FROM AdminBanner b WHERE b.imageFileId = f.id)
            """)
    List<Long> findUnlinkedSince(@Param("before") LocalDateTime before);

    @Modifying(flushAutomatically = true)
    @Query("UPDATE ContentFile f SET f.unlinkedAt = :now WHERE f.id IN :ids")
    void markUnlinked(@Param("ids") Collection<Long> ids, @Param("now") LocalDateTime now);

    /** 쓰는 곳이 없는 파일을 지우기 전에, 삭제한 공지에 남아 있는 연결을 끊는다. */
    @Modifying(flushAutomatically = true)
    @Query(value = "DELETE FROM notice_attachments WHERE file_id = :id", nativeQuery = true)
    void deleteRemainingLinks(@Param("id") Long id);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM ContentFile f WHERE f.id = :id")
    void deleteRow(@Param("id") Long id);
}
