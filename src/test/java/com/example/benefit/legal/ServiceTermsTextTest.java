package com.example.benefit.legal;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.consent.entity.ConsentTerm;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.repository.ConsentTermRepository;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 마이그레이션으로 넣은 이용약관 전문. 약관 화면은 현재 버전을, 가입 동의 화면은 동의 항목의 버전으로 전문을 부른다. */
class ServiceTermsTextTest extends ApiTestSupport {

    private static final LocalDate EFFECTIVE_FROM = LocalDate.of(2026, 12, 28);

    @Autowired
    LegalDocumentRepository legalDocumentRepository;

    @Autowired
    ConsentTermRepository consentTermRepository;

    @Test
    void 시행일부터_임시_문구_대신_이용약관_전문을_보여준다() {
        LegalDocumentEntity current = currentTerms(EFFECTIVE_FROM);

        assertThat(current.getContent()).doesNotContain("개발용 초안")
                .startsWith("제1조 (목적)").contains("최종 지원 여부는 담당 기관 심사로 결정돼요")
                .contains("2026년 12월 28일부터 시행해요");
        assertThat(current.getEffectiveFrom()).isEqualTo(EFFECTIVE_FROM);
    }

    @Test
    void 가입_동의_화면의_버전도_같은_전문을_가리킨다() {
        ConsentTerm agreed = consentTermRepository.findCurrent(EFFECTIVE_FROM).get(ConsentType.TERMS);

        assertThat(agreed.getVersion()).isEqualTo(EFFECTIVE_FROM);
        assertThat(agreed.isMandatory()).isTrue();
        assertThat(currentTerms(EFFECTIVE_FROM).getVersion()).isEqualTo(agreed.getVersion().toString());
    }

    @Test
    void 예전에_동의한_버전은_그대로_남는다() {
        assertThat(currentTerms(EFFECTIVE_FROM.minusDays(1)).getVersion()).isEqualTo("2026-12-01");
        assertThat(consentTermRepository.findCurrent(EFFECTIVE_FROM.minusDays(1)).get(ConsentType.TERMS).getVersion())
                .isEqualTo(LocalDate.of(2026, 12, 1));
    }

    private LegalDocumentEntity currentTerms(LocalDate date) {
        return legalDocumentRepository.findFirstByTypeAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(
                LegalDocumentType.TERMS, date).orElseThrow();
    }
}
