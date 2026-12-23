package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.common.enums.Category;
import org.junit.jupiter.api.Test;

class PolicyCategoriesTest {

    @Test
    void 원천_분야로_정한다() {
        assertThat(PolicyCategories.classify("주거·자립", "청년 월세 한시 특별지원")).isEqualTo(Category.HOUSING);
        assertThat(PolicyCategories.classify("고용·창업", "국민취업지원제도")).isEqualTo(Category.EMPLOYMENT);
        assertThat(PolicyCategories.classify("보건·의료", "청년 마음건강 지원")).isEqualTo(Category.HEALTH);
        assertThat(PolicyCategories.classify("임신·출산", "첫만남이용권")).isEqualTo(Category.FAMILY);
        assertThat(PolicyCategories.classify("생활안정", "기초생활 생계급여")).isEqualTo(Category.LIVING);
        assertThat(PolicyCategories.classify("일자리 > 창업", "청년 창업 지원")).isEqualTo(Category.EMPLOYMENT);
    }

    @Test
    void 여러_분야가_나오면_좁은_분야를_고른다() {
        assertThat(PolicyCategories.classify("주거,생활지원", "주거급여")).isEqualTo(Category.HOUSING);
        assertThat(PolicyCategories.classify("신체건강, 생활지원", "의료급여")).isEqualTo(Category.HEALTH);
        assertThat(PolicyCategories.classify("서민금융, 생활지원", "햇살론")).isEqualTo(Category.ASSET);
        assertThat(PolicyCategories.classify("복지문화 > 취약계층 및 금융지원", "청년 마음 대출")).isEqualTo(Category.ASSET);
    }

    @Test
    void 보육_교육은_정책명에_보육_아동_같은_말이_있을_때만_육아로_본다() {
        assertThat(PolicyCategories.classify("보육·교육", "영유아 보육료 지원")).isEqualTo(Category.FAMILY);
        assertThat(PolicyCategories.classify("보육·교육", "초등 방과후 교육비 지원")).isEqualTo(Category.SCHOLARSHIP_EDU);
    }

    @Test
    void 정책명에_장학이나_저축이_있으면_원천_분야보다_앞선다() {
        assertThat(PolicyCategories.classify("생활안정", "희망사다리 장학금")).isEqualTo(Category.SCHOLARSHIP_EDU);
        assertThat(PolicyCategories.classify("고용·창업", "청년내일저축계좌")).isEqualTo(Category.ASSET);
        assertThat(PolicyCategories.classify(null, "청년도약계좌")).isEqualTo(Category.ASSET);
    }

    @Test
    void 원천_분야가_없거나_맞지_않으면_정책명으로_찾고_그래도_없으면_null() {
        assertThat(PolicyCategories.classify(null, "청년 마음건강 바우처")).isEqualTo(Category.HEALTH);
        assertThat(PolicyCategories.classify("행정·안전", "청년 월세 지원")).isEqualTo(Category.HOUSING);
        assertThat(PolicyCategories.classify("행정·안전", "민원 수수료 감면")).isNull();
        assertThat(PolicyCategories.classify("참여권리 > 청년참여", "청년정책 참여단")).isNull();
        assertThat(PolicyCategories.classify(null, null)).isNull();
    }
}
