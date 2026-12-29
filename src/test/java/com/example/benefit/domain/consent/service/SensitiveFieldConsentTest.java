package com.example.benefit.domain.consent.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.consent.entity.ConsentTerm;
import com.example.benefit.domain.consent.entity.ConsentType;
import com.example.benefit.domain.consent.repository.ConsentRepository;
import com.example.benefit.domain.consent.repository.ConsentTermRepository;
import com.example.benefit.followup.FollowUpQuestionCatalog;
import com.example.benefit.support.ApiTestSupport;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 민감정보 동의 문구에 적힌 항목과 동의를 받아야 답할 수 있는 항목이 어긋나지 않는지 본다. */
class SensitiveFieldConsentTest extends ApiTestSupport {

    @Autowired
    ConsentTermRepository consentTermRepository;

    @Autowired
    ConsentRepository consentRepository;

    @Autowired
    ConsentService consentService;

    @Autowired
    FollowUpQuestionCatalog catalog;

    @Test
    void 민감_질문은_모두_동의를_확인한다() {
        assertThat(ConsentService.SENSITIVE_FIELDS.keySet()).containsExactlyInAnyOrderElementsOf(
                catalog.fields().stream().filter(catalog::isSensitive).toList());
    }

    @Test
    void 임신과_출산은_그_항목을_적은_동의_문구부터_쓴다() {
        LocalDate added = ConsentService.SENSITIVE_FIELDS.get("pregnancyStatus");

        assertThat(sensitiveOn(added.minusDays(1)).collectedItemList()).noneMatch(item -> item.contains("임신"));
        ConsentTerm term = sensitiveOn(added);
        assertThat(term.getVersion()).isEqualTo(added);
        assertThat(term.isMandatory()).isFalse();
        assertThat(term.collectedItemList()).hasSize(5).contains("장애 여부").anyMatch(item -> item.contains("임신·출산"));
    }

    @Test
    void 동의한_문구에_적힌_항목만_쓸_수_있다() {
        assertThat(consentService.disabledFields(1L)).as("동의 전").containsExactlyElementsOf(ConsentService.SENSITIVE_FIELDS.keySet());

        LocalDate added = ConsentService.SENSITIVE_FIELDS.get("pregnancyStatus");
        consentRepository.append(1L, ConsentType.SENSITIVE, LocalDate.of(2026, 12, 1), true, NOW);
        assertThat(consentService.disabledFields(1L)).as("예전 문구").containsExactly("pregnancyStatus");
        consentRepository.append(1L, ConsentType.SENSITIVE, added, true, NOW);
        assertThat(consentService.disabledFields(1L)).as("새 문구").isEmpty();
        consentRepository.append(1L, ConsentType.SENSITIVE, added, false, NOW);
        assertThat(consentService.disabledFields(1L)).as("철회").containsExactlyElementsOf(ConsentService.SENSITIVE_FIELDS.keySet());
    }

    private ConsentTerm sensitiveOn(LocalDate day) {
        return consentTermRepository.findCurrent(day).get(ConsentType.SENSITIVE);
    }
}
