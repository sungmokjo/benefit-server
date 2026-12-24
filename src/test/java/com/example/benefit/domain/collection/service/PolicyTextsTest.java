package com.example.benefit.domain.collection.service;

import static com.example.benefit.domain.collection.service.PolicyTexts.tidy;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** 예시는 모두 원천이 실제로 보낸 글이다. */
class PolicyTextsTest {

    @Test
    void HTML_표기를_글자로_푼다() {
        assertThat(tidy("&quot;노벨 문학도시 장흥을 즐겨라!&quot; 지역탐방 프로그램 운영"))
                .isEqualTo("\"노벨 문학도시 장흥을 즐겨라!\" 지역탐방 프로그램 운영");
        assertThat(tidy("네트워크 등 교류&middot;협력 지원")).isEqualTo("네트워크 등 교류·협력 지원");
        assertThat(tidy("&lt;자기주도형&gt; &apos;서구 청년도전지원센터&apos;")).isEqualTo("<자기주도형> '서구 청년도전지원센터'");
        assertThat(tidy("&#9312; 자동차사고\n&#x2461; 제1&sim;2급")).isEqualTo("① 자동차사고\n② 제1∼2급");
    }

    @Test
    void 여러_번_감싼_HTML_표기도_끝까지_푼다() {
        assertThat(tidy("원서접수(시&amp;bull;군)")).isEqualTo("원서접수(시•군)");
        assertThat(tidy("※&amp;amp;lsquo;주택도시기금&amp;amp;rsquo;의")).isEqualTo("※‘주택도시기금’의");
    }

    @Test
    void 링크의_구분자는_풀고_HTML_표기가_아닌_것은_그대로_둔다() {
        assertThat(tidy("https://www.donggu.kr/board.es?mid=a10101010000&amp;bid=0001#content"))
                .isEqualTo("https://www.donggu.kr/board.es?mid=a10101010000&bid=0001#content");
        assertThat(tidy("https://a.kr/view?id=1&copy=2&lt=3")).isEqualTo("https://a.kr/view?id=1&copy=2&lt=3");
        assertThat(tidy("R&D; F&B / 온라인 커머스")).isEqualTo("R&D; F&B / 온라인 커머스");
    }

    @Test
    void 글꼴이_없으면_네모로_보이는_기호를_보통_글자로_바꾼다() {
        assertThat(tidy("대학생 결혼\uF09E육아 예비교실")).isEqualTo("대학생 결혼·육아 예비교실");
        assertThat(tidy("읍\uF0A0면\uF0A0동 행정복지센터")).isEqualTo("읍·면·동 행정복지센터");
        assertThat(tidy("\uF06D 신청방법: 방문신청")).isEqualTo("❍ 신청방법: 방문신청");
        assertThat(tidy("\uF081 신분증\n\uF082 인감증명서\n\uF08A 통장사본")).isEqualTo("① 신분증\n② 인감증명서\n⑩ 통장사본");
        assertThat(tidy("(‘25년) 25~39세 \uF0E8 (‘26년) 세부계획")).isEqualTo("(‘25년) 25~39세 → (‘26년) 세부계획");
        // 한글 프로그램 전용 기호(U+F03C5)처럼 모양을 알 수 없으면 •로 둔다
        assertThat(tidy(Character.toString(0xF03C5) + " 사업목적 : 창업 지원")).isEqualTo("• 사업목적 : 창업 지원");
    }

    @Test
    void 제어_문자와_줄_끝의_역슬래시를_지운다() {
        assertThat(tidy("소지한 사람\u001E\n\f ○ 조례\n•\u0007예술인")).isEqualTo("소지한 사람\n ○ 조례\n•예술인");
        assertThat(tidy("연간 임차료의 30% \\\n ※ 공고문 참고 \\")).isEqualTo("연간 임차료의 30%\n ※ 공고문 참고");
        assertThat(tidy("가\\나")).isEqualTo("가\\나");
    }

    @Test
    void 줄바꿈과_공백을_정리하고_남는_글이_없으면_null이다() {
        assertThat(tidy(" 가\r\n나&nbsp;다  \r\n\r\n\r\n\r\n라\u00A0")).isEqualTo("가\n나 다\n\n라");
        assertThat(tidy(null)).isNull();
        assertThat(tidy(" \n ")).isNull();
        assertThat(tidy("&nbsp;")).isNull();
    }

    @Test
    void 다시_다듬어도_결과가_같다() {
        // 달라지면 서버가 켜질 때 고친 글과 다음에 수집한 글이 어긋나 '내용 변경' 알림이 잘못 나간다
        assertThat(tidy("연간 임차료의 30% \\\u3000")).isEqualTo("연간 임차료의 30%");
        assertThat(tidy("시&\u0007middot;군")).isEqualTo("시·군");
        assertThat(tidy("&amp;amp;amp;amp;amp;quot;가&amp;amp;amp;amp;amp;quot;")).isEqualTo("\"가\"");

        String[] pieces = {"가", " ", "\n", "\r", "\\", "\u3000", "\u00A0", "\u2028", "&nbsp;", "&amp;", "&", "quot;", "amp;", "\u0007",
                "\uF06D", "&#10;", "&#12288;", "&apos;", "&#55357;", "…"};
        Random random = new Random(75);
        for (int i = 0; i < 100_000; i++) {
            String text = random.ints(1 + random.nextInt(7), 0, pieces.length).mapToObj(n -> pieces[n]).collect(Collectors.joining());
            String tidied = tidy(text);
            assertThat(tidy(tidied)).as(text).isEqualTo(tidied);
        }
    }

    @Test
    void 짝이_없는_이모지_반쪽은_지우고_온전한_이모지는_둔다() {
        assertThat(tidy("축하 &#55357; 지원")).isEqualTo("축하  지원");
        assertThat(tidy("축하 &#55357;&#56832; \uD83D\uDE00 &#128512;")).isEqualTo("축하 \uD83D\uDE00 \uD83D\uDE00 \uD83D\uDE00");
    }
}
