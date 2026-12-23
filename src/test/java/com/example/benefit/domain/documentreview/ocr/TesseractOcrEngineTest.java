package com.example.benefit.domain.documentreview.ocr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.benefit.domain.documentreview.service.DocumentFileType;
import com.example.benefit.domain.documentreview.service.OcrUnavailableException;
import org.junit.jupiter.api.Test;

class TesseractOcrEngineTest {

    @Test
    void 프로그램이_없는_서버면_읽을_수_없다고_한다() {
        TesseractOcrEngine engine = new TesseractOcrEngine(new OcrProperties("no-such-tesseract", "no-such-pdftoppm", ""));

        assertThat(engine.available()).isFalse();
        assertThatThrownBy(() -> engine.read(new byte[0], DocumentFileType.PNG)).isInstanceOf(OcrUnavailableException.class);
    }

    @Test
    void 앞에_붙일_명령은_빈칸으로_나눈다() {
        assertThat(new OcrProperties("tesseract", "pdftoppm", " setpriv --reuid=nobody  prlimit ").prefix())
                .containsExactly("setpriv", "--reuid=nobody", "prlimit");
        assertThat(new OcrProperties("tesseract", "pdftoppm", "").prefix()).isEmpty();
    }
}
