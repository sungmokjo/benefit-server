package com.example.benefit.domain.documentreview.ocr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

class TesseractTextTest {

    private static final String HEADER =
            "level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext";

    @Test
    void 가까운_글자는_붙이고_떨어진_낱말은_띄우고_줄을_나눈다() {
        String tsv = String.join("\n", HEADER,
                line(40), word(100, 40, 90, "주민"), word(142, 40, 80, "등록"), word(200, 40, 70, "등본"),
                line(20), word(100, 60, 50, "성명:"), word(170, 60, 50, "홍길동"));

        TesseractText text = TesseractText.parse(tsv);

        assertThat(text.text()).isEqualTo("주민등록 등본\n성명: 홍길동");
        assertThat(text.characters()).isEqualTo(12);
        assertThat(text.confidence()).isEqualTo((0.9 * 2 + 0.8 * 2 + 0.7 * 2 + 0.5 * 6) / 12, within(1e-9));
    }

    @Test
    void 읽은_글자가_없으면_신뢰도는_0이다() {
        assertThat(TesseractText.parse(HEADER + "\n" + line(20) + "\n" + word(1, 1, -1, " "))).isEqualTo(new TesseractText("", 0, 0));
        assertThat(TesseractText.parse("").confidence()).isZero();
    }

    @Test
    void 여러_쪽은_이어_붙이고_신뢰도는_글자_수로_평균한다() {
        TesseractText joined = TesseractText.join(List.of(
                new TesseractText("첫 쪽", 1.8, 2), new TesseractText("", 0, 0), new TesseractText("둘째 쪽", 1.2, 3)));

        assertThat(joined.text()).isEqualTo("첫 쪽\n둘째 쪽");
        assertThat(joined.confidence()).isEqualTo(0.6, within(1e-9));
    }

    private static String line(int height) {
        return "4\t1\t1\t1\t1\t0\t100\t100\t500\t" + height + "\t-1\t";
    }

    private static String word(int left, int width, int confidence, String text) {
        return "5\t1\t1\t1\t1\t1\t" + left + "\t100\t" + width + "\t30\t" + confidence + "\t" + text;
    }
}
