package com.example.benefit;

import com.example.benefit.banner.BannerEntity;
import com.example.benefit.banner.BannerRepository;
import com.example.benefit.banner.BannerService;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.faq.FaqCategory;
import com.example.benefit.faq.FaqEntity;
import com.example.benefit.faq.FaqRepository;
import com.example.benefit.faq.FaqService;
import com.example.benefit.inquiry.InquiryService;
import com.example.benefit.inquiry.InquiryStatus;
import com.example.benefit.inquiry.dto.InquiryCreateRequest;
import com.example.benefit.legal.LegalDocumentEntity;
import com.example.benefit.legal.LegalDocumentRepository;
import com.example.benefit.legal.LegalDocumentService;
import com.example.benefit.legal.LegalDocumentType;
import com.example.benefit.legal.dto.LegalDocumentCreateRequest;
import com.example.benefit.notice.NoticeEntity;
import com.example.benefit.notice.NoticeRepository;
import com.example.benefit.notice.NoticeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 서비스 공통(공지·배너·FAQ·1:1 문의·약관 문서) 영속화·조회 규칙 검증.
 * <p>전체 컨텍스트를 H2로 띄운다.
 */
@SpringBootTest
@Transactional
class ServiceCommonPersistenceTest {

    @Autowired NoticeRepository noticeRepository;
    @Autowired NoticeService noticeService;
    @Autowired BannerRepository bannerRepository;
    @Autowired BannerService bannerService;
    @Autowired FaqRepository faqRepository;
    @Autowired FaqService faqService;
    @Autowired InquiryService inquiryService;
    @Autowired LegalDocumentRepository legalDocumentRepository;
    @Autowired LegalDocumentService legalDocumentService;

    @Test
    void notices_show_published_only_pinned_first() {
        OffsetDateTime now = KstTime.now();
        noticeRepository.save(NoticeEntity.create("일반", "내용", false, now.minusDays(1)));
        NoticeEntity pinned = noticeRepository.save(NoticeEntity.create("고정", "내용", true, now.minusDays(3)));
        NoticeEntity future = noticeRepository.save(NoticeEntity.create("예약", "내용", false, now.plusDays(1)));

        NoticeService.NoticePage page = noticeService.list(0, 20);

        assertThat(page.items()).extracting("title").containsExactly("고정", "일반");
        assertThat(page.meta().totalElements()).isEqualTo(2);
        assertThat(noticeService.get(pinned.getId()).content()).isEqualTo("내용");
        assertThatThrownBy(() -> noticeService.get(future.getId())).isInstanceOf(ApiException.class);
    }

    @Test
    void banners_show_active_within_period_in_order() {
        OffsetDateTime now = KstTime.now();
        bannerRepository.save(BannerEntity.create("둘째", "https://img/2", null, 2, true, null, null));
        bannerRepository.save(BannerEntity.create("첫째", "https://img/1", "/benefits", 1, true, now.minusDays(1), now.plusDays(1)));
        bannerRepository.save(BannerEntity.create("꺼짐", "https://img/3", null, 0, false, null, null));
        bannerRepository.save(BannerEntity.create("종료", "https://img/4", null, 0, true, null, now.minusHours(1)));

        assertThat(bannerService.visibleBanners()).extracting("title").containsExactly("첫째", "둘째");
    }

    @Test
    void faqs_filter_by_category_and_hide_invisible() {
        faqRepository.deleteAll();
        faqRepository.save(FaqEntity.create(FaqCategory.ETC, "기타 질문", "답", 1, true));
        faqRepository.save(FaqEntity.create(FaqCategory.ACCOUNT, "계정 질문", "답", 1, true));
        faqRepository.save(FaqEntity.create(FaqCategory.ACCOUNT, "숨김", "답", 2, false));

        assertThat(faqService.list(null)).extracting("question").containsExactly("계정 질문", "기타 질문");
        assertThat(faqService.list(FaqCategory.ETC)).extracting("question").containsExactly("기타 질문");
    }

    @Test
    void inquiries_are_scoped_to_member() {
        var created = inquiryService.create(10L, new InquiryCreateRequest("bug", " 화면 오류 ", "내용"));
        inquiryService.create(99L, new InquiryCreateRequest("ETC", "남의 문의", "내용"));

        assertThat(created.status()).isEqualTo(InquiryStatus.RECEIVED);
        assertThat(created.title()).isEqualTo("화면 오류");
        assertThat(inquiryService.list(10L, 0, 20).items()).singleElement()
                .satisfies(i -> assertThat(i.inquiryId()).isEqualTo(created.inquiryId()));
    }

    @Test
    void legal_document_returns_current_version_and_lists_all() {
        legalDocumentRepository.deleteAll();
        LocalDate today = KstTime.today();
        legalDocumentRepository.save(LegalDocumentEntity.create(LegalDocumentType.TERMS, "v1", "약관", "옛 약관", today.minusMonths(2)));
        legalDocumentRepository.save(LegalDocumentEntity.create(LegalDocumentType.TERMS, "v2", "약관", "현재 약관", today.minusDays(1)));
        legalDocumentRepository.save(LegalDocumentEntity.create(LegalDocumentType.TERMS, "v3", "약관", "개정 예정", today.plusDays(7)));

        assertThat(legalDocumentService.get(LegalDocumentType.TERMS, null).content()).isEqualTo("현재 약관");
        assertThat(legalDocumentService.get(LegalDocumentType.TERMS, "v1").current()).isFalse();
        assertThat(legalDocumentService.versions(LegalDocumentType.TERMS))
                .extracting("version", "current", "upcoming")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("v3", false, true),
                        org.assertj.core.groups.Tuple.tuple("v2", true, false),
                        org.assertj.core.groups.Tuple.tuple("v1", false, false));
        assertThat(LegalDocumentType.from("privacy-policy")).isEqualTo(LegalDocumentType.PRIVACY_POLICY);
    }

    @Test
    void admin_registers_new_legal_version_that_becomes_current() {
        legalDocumentRepository.deleteAll();
        LocalDate today = KstTime.today();
        legalDocumentRepository.save(LegalDocumentEntity.create(LegalDocumentType.TERMS, "draft", "약관", "임시 문구", today.minusDays(10)));

        var created = legalDocumentService.create(
                new LegalDocumentCreateRequest("terms", "2026-12-21", "서비스 이용약관", "확정 문구", today));

        assertThat(created.current()).isTrue();
        assertThat(legalDocumentService.get(LegalDocumentType.TERMS, null).content()).isEqualTo("확정 문구");
        // 같은 버전 재등록, 과거 시행일은 거절
        assertThatThrownBy(() -> legalDocumentService.create(
                new LegalDocumentCreateRequest("TERMS", "2026-12-21", "약관", "x", today))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> legalDocumentService.create(
                new LegalDocumentCreateRequest("TERMS", "old", "약관", "x", today.minusDays(1)))).isInstanceOf(ApiException.class);
    }
}
