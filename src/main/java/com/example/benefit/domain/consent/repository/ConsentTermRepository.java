package com.example.benefit.domain.consent.repository;

import com.example.benefit.domain.consent.entity.ConsentTerm;
import com.example.benefit.domain.consent.entity.ConsentType;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ConsentTermRepository {

    private final JdbcClient jdbcClient;

    /** 항목별로 오늘 적용 중인(적용 시작일이 가장 늦은) 버전. */
    public Map<ConsentType, ConsentTerm> findCurrent(LocalDate today) {
        List<ConsentTerm> effective = jdbcClient.sql("SELECT * FROM consent_terms WHERE effective_from <= :today")
                .param("today", today)
                .query(ConsentTerm.class)
                .list();
        Map<ConsentType, ConsentTerm> current = new EnumMap<>(ConsentType.class);
        effective.stream()
                .sorted(Comparator.comparing(ConsentTerm::effectiveFrom))
                .forEach(term -> current.put(term.consentType(), term));
        return current;
    }
}
