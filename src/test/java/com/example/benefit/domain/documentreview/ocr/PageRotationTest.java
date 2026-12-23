package com.example.benefit.domain.documentreview.ocr;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class PageRotationTest {

    @Test
    void 방향을_확신하면_그대로_따른다() {
        assertThat(PageRotation.sure(osd(90, "12.40"))).hasValue(90);
        assertThat(PageRotation.sure(osd(0, "5.00"))).hasValue(0);
    }

    @Test
    void 방향을_확신하지_못하면_따르지_않는다() {
        assertThat(PageRotation.sure(osd(180, "0.15"))).isEmpty();
        assertThat(PageRotation.sure("Too few characters. Skipping this page")).isEmpty();
        assertThat(PageRotation.sure("")).isEmpty();
    }

    @Test
    void 확신이_없으면_가장_잘_읽히는_방향을_고른다() throws Exception {
        Map<Integer, TesseractText> readings = Map.of(
                0, new TesseractText("거꾸로 읽어 글자만 많음", 34, 78),
                90, new TesseractText("", 0, 0),
                180, new TesseractText("영수증", 2.8, 3),
                270, new TesseractText("옆으로", 1.2, 3));

        assertThat(PageRotation.mostReadable(readings::get)).isEqualTo(180);
    }

    @Test
    void 어느_방향으로도_글자가_없으면_돌리지_않는다() throws Exception {
        assertThat(PageRotation.mostReadable(degrees -> new TesseractText("", 0, 0))).isZero();
    }

    private static String osd(int rotate, String confidence) {
        return "Page number: 0\nOrientation in degrees: 180\nRotate: " + rotate + "\nOrientation confidence: " + confidence
                + "\nScript: Korean\nScript confidence: 1.00\n";
    }
}
