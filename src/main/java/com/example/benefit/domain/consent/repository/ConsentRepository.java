package com.example.benefit.domain.consent.repository;

import com.example.benefit.domain.consent.entity.Consent;
import com.example.benefit.domain.consent.entity.ConsentType;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** 동의 이력은 쌓기만 한다(덮어쓰지 않음). */
public interface ConsentRepository extends Repository<Consent, Long> {

    Consent save(Consent consent);

    List<Consent> findByMemberIdOrderByIdAsc(Long memberId);

    Optional<Consent> findFirstByMemberIdAndConsentTypeOrderByIdDesc(Long memberId, ConsentType consentType);

    /** {@link #findFirstByMemberIdAndConsentTypeOrderByIdDesc}와 같고, 트랜잭션이 끝날 때까지 그 행을 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Consent> findTopByMemberIdAndConsentTypeOrderByIdDesc(Long memberId, ConsentType consentType);

    /** 가장 최근 이력이 '동의하지 않음'인 회원. 이력이 없는 회원은 넣지 않는다. */
    @Query("""
            SELECT c.memberId FROM Consent c
             WHERE c.consentType = :type AND c.agreed = FALSE
               AND c.id = (SELECT MAX(latest.id) FROM Consent latest
                            WHERE latest.memberId = c.memberId AND latest.consentType = :type)
             ORDER BY c.memberId
            """)
    List<Long> findMemberIdsNotAgreed(@Param("type") ConsentType type);

    /** 항목별 가장 최근 동의. */
    default Map<ConsentType, Consent> findLatest(Long memberId) {
        Map<ConsentType, Consent> latest = new EnumMap<>(ConsentType.class);
        findByMemberIdOrderByIdAsc(memberId).forEach(consent -> latest.put(consent.getConsentType(), consent));
        return latest;
    }

    default Optional<Consent> findLatest(Long memberId, ConsentType type) {
        return findFirstByMemberIdAndConsentTypeOrderByIdDesc(memberId, type);
    }

    default void append(Long memberId, ConsentType type, LocalDate version, boolean agreed, LocalDateTime at) {
        save(Consent.of(memberId, type, version, agreed, at));
    }
}
