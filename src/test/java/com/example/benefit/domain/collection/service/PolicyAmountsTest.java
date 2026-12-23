package com.example.benefit.domain.collection.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.benefit.domain.collection.service.PolicyAmounts.Amount;
import com.example.benefit.domain.policy.entity.AmountCycle;
import org.junit.jupiter.api.Test;

class PolicyAmountsTest {

    @Test
    void 금액이_하나면_글과_금액_주기_정액_여부를_채운다() {
        assertThat(PolicyAmounts.find("월 최대 20만원 지원(최대 12개월)"))
                .isEqualTo(new Amount("월 최대 20만원 지원(최대 12개월)", 200_000L, AmountCycle.MONTHLY, false));
        assertThat(PolicyAmounts.find("○ 지원금액: 월 50만 원\n○ 지원기간: 6개월"))
                .isEqualTo(new Amount("월 50만 원", 500_000L, AmountCycle.MONTHLY, true));
        assertThat(PolicyAmounts.find("연 1회 최대 100만원"))
                .isEqualTo(new Amount("연 1회 최대 100만원", 1_000_000L, AmountCycle.YEARLY, false));
        assertThat(PolicyAmounts.find("출산 시 1회 200만원 지급"))
                .isEqualTo(new Amount("출산 시 1회 200만원 지급", 2_000_000L, AmountCycle.ONCE, true));
        assertThat(PolicyAmounts.find("학기당 1,500,000원"))
                .isEqualTo(new Amount("학기당 1,500,000원", 1_500_000L, null, true));
    }

    @Test
    void 억_천만_단위와_소수를_원으로_바꾼다() {
        assertThat(PolicyAmounts.won("1억 5천만")).isEqualTo(150_000_000L);
        assertThat(PolicyAmounts.won("1억 5,000만")).isEqualTo(150_000_000L);
        assertThat(PolicyAmounts.won("3.3만")).isEqualTo(33_000L);
        assertThat(PolicyAmounts.won("5천")).isEqualTo(5_000L);
        assertThat(PolicyAmounts.won("1,000,000")).isEqualTo(1_000_000L);
        assertThat(PolicyAmounts.find("전세자금 1억 5천만원 한도 대출").value()).isEqualTo(150_000_000L);
    }

    @Test
    void 날짜의_월이나_청년의_년은_주기로_보지_않는다() {
        assertThat(PolicyAmounts.find("3월부터 매월 10만원").cycle()).isEqualTo(AmountCycle.MONTHLY);
        assertThat(PolicyAmounts.find("2027년 3월 30만원 지급").cycle()).isNull();
        assertThat(PolicyAmounts.find("청년 30만원 지급").cycle()).isNull();
    }

    @Test
    void 금액이_여러_가지거나_범위면_글만_남긴다() {
        assertThat(PolicyAmounts.find("1인 가구 월 30만원, 2인 가구 월 40만원"))
                .isEqualTo(new Amount("1인 가구 월 30만원, 2인 가구 월 40만원", null, null, false));
        assertThat(PolicyAmounts.find("10~30만원 차등 지급"))
                .isEqualTo(new Amount("10~30만원 차등 지급", null, null, false));
    }

    @Test
    void 소득_재산_기준이나_미만_초과가_붙은_금액은_지원_금액이_아니다() {
        assertThat(PolicyAmounts.find("월 소득 200만원 이하 청년에게 월 20만원 지원"))
                .isEqualTo(new Amount("월 소득 200만원 이하 청년에게 월 20만원 지원", 200_000L, AmountCycle.MONTHLY, true));
        assertThat(PolicyAmounts.find("재산 1억원 미만 가구")).isNull();
        assertThat(PolicyAmounts.find("학기당 등록금 범위 내 차등 지원")).isNull();
        assertThat(PolicyAmounts.find(null)).isNull();
    }

    @Test
    void 긴_줄은_금액이_든_문장만_남긴다() {
        String content = "이 사업은 지역에 사는 청년의 주거비 부담을 덜기 위해 국토교통부와 지방자치단체가 함께 운영하는 사업입니다. "
                + "무주택 청년에게 월 최대 20만원을 최대 12개월 동안 지원합니다. 자세한 내용은 복지로에서 확인하세요.";

        assertThat(PolicyAmounts.find(content).text()).isEqualTo("무주택 청년에게 월 최대 20만원을 최대 12개월 동안 지원합니다.");
    }
}
