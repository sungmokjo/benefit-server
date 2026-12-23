package com.example.benefit.domain.documentreview.ocr;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class JpegScansTest {

    private static final BufferedImage IMAGE = new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB);

    @Test
    void 한_번에_그리는_JPEG와_여러_번_나눠_그리는_JPEG를_구분한다() {
        assertThat(JpegScans.isMultiScan(ImageSamples.jpeg(IMAGE, false))).isFalse();
        assertThat(JpegScans.isMultiScan(ImageSamples.jpeg(IMAGE, true))).isTrue();
    }

    @Test
    void JPEG가_아니면_해당하지_않고_구조를_알_수_없으면_여러_번_그리는_것으로_본다() {
        assertThat(JpegScans.isMultiScan(ImageSamples.png(IMAGE))).isFalse();
        assertThat(JpegScans.isMultiScan(new byte[0])).isFalse();
        assertThat(JpegScans.isMultiScan(Arrays.copyOf(ImageSamples.jpeg(IMAGE, false), 30))).isTrue();
    }
}
