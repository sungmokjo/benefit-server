package com.example.benefit.domain.consent.repository;

import com.example.benefit.domain.consent.entity.ConsentTerm;
import com.example.benefit.domain.consent.entity.ConsentType;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.repository.Repository;

public interface ConsentTermRepository extends Repository<ConsentTerm, ConsentTerm.Key> {

    List<ConsentTerm> findByEffectiveFromLessThanEqualOrderByEffectiveFromAsc(LocalDate today);

    /** 항목별로 오늘 적용 중인(적용 시작일이 가장 늦은) 버전. */
    default Map<ConsentType, ConsentTerm> findCurrent(LocalDate today) {
        Map<ConsentType, ConsentTerm> current = new EnumMap<>(ConsentType.class);
        findByEffectiveFromLessThanEqualOrderByEffectiveFromAsc(today).forEach(term -> current.put(term.getConsentType(), term));
        return current;
    }
}
