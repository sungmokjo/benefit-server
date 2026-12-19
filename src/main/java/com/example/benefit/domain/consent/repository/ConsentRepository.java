package com.example.benefit.domain.consent.repository;

import com.example.benefit.domain.consent.entity.Consent;
import com.example.benefit.domain.consent.entity.ConsentType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 동의 이력은 INSERT만 한다(덮어쓰지 않음). */
@Repository
@RequiredArgsConstructor
public class ConsentRepository {

    private final JdbcClient jdbcClient;

    public Map<ConsentType, Consent> findLatest(Long memberId) {
        Map<ConsentType, Consent> latest = new EnumMap<>(ConsentType.class);
        jdbcClient.sql("SELECT * FROM consents WHERE member_id = :memberId ORDER BY id")
                .param("memberId", memberId)
                .query(Consent.class)
                .list()
                .forEach(consent -> latest.put(consent.consentType(), consent));
        return latest;
    }

    public Optional<Consent> findLatest(Long memberId, ConsentType type) {
        return jdbcClient.sql("""
                        SELECT * FROM consents WHERE member_id = :memberId AND consent_type = :type
                        ORDER BY id DESC LIMIT 1
                        """)
                .param("memberId", memberId)
                .param("type", type.name())
                .query(Consent.class)
                .optional();
    }

    public void append(Long memberId, ConsentType type, LocalDate version, boolean agreed, LocalDateTime at) {
        jdbcClient.sql("""
                        INSERT INTO consents (member_id, consent_type, version, agreed, created_at)
                        VALUES (:memberId, :type, :version, :agreed, :createdAt)
                        """)
                .param("memberId", memberId)
                .param("type", type.name())
                .param("version", version)
                .param("agreed", agreed)
                .param("createdAt", at)
                .update();
    }
}
