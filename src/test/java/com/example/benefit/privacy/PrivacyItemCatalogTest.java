package com.example.benefit.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.followup.FollowUpQuestionCatalog;
import org.junit.jupiter.api.Test;

class PrivacyItemCatalogTest {

    /** 목록에 없으면 내 정보 열람 화면에 이름과 쓰는 까닭 대신 영문 키가 나온다. */
    @Test
    void 회원에게_묻는_항목은_모두_이름과_쓰는_까닭이_있다() {
        FollowUpQuestionCatalog catalog = new FollowUpQuestionCatalog();

        assertThat(catalog.fields()).allSatisfy(field ->
                assertThat(PrivacyItemCatalog.find(catalog.storageKeyOf(field))).as(field).isPresent());
    }

    /** 임신·출산 답은 여섯 달 뒤에 지운다(OnboardingStore). 개인정보 화면의 보관 기간도 그렇게 알려야 한다. */
    @Test
    void 임신과_출산_답은_여섯_달_뒤에_지운다고_알린다() {
        assertThat(PrivacyItemCatalog.find("pregnancyStatus").orElseThrow().retention())
                .isEqualTo("답한 지 6개월 뒤, 동의 철회 또는 탈퇴 시 즉시 파기");
    }
}
