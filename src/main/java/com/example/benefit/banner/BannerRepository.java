package com.example.benefit.banner;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 배너 리포지토리.
 */
public interface BannerRepository extends JpaRepository<BannerEntity, Long> {

    /** 지금 노출 중인 배너(노출 순서대로). */
    @Query("select b from BannerEntity b "
            + "where b.active = true "
            + "and (b.startAt is null or b.startAt <= :now) "
            + "and (b.endAt is null or b.endAt > :now) "
            + "order by b.sortOrder asc, b.id asc")
    List<BannerEntity> findVisible(@Param("now") OffsetDateTime now);
}
