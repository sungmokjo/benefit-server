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
}
