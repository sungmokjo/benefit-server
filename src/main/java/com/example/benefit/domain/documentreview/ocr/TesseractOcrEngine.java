package com.example.benefit.domain.documentreview.ocr;

import com.example.benefit.domain.documentreview.service.DocumentFileType;
import com.example.benefit.domain.documentreview.service.OcrEngine;
import com.example.benefit.domain.documentreview.service.OcrResult;
import com.example.benefit.domain.documentreview.service.OcrUnavailableException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 서버에 설치한 Tesseract로 사진·스캔 PDF를 읽는다. 원본을 밖으로 보내지 않고 디스크에도 남기지 않는다.
 * <p>
 * 프로그램이 없는 서버(개발 PC 등)에서는 {@link #available()}이 false이고, 글자가 들어 있는 PDF만 검토할 수 있다.
 */
@Slf4j
@Component
class TesseractOcrEngine implements OcrEngine {

    /** 스캔 PDF는 앞에서부터 이만큼만 읽는다. */
    static final int MAX_PAGES = 5;
    /** 본문을 읽는 크기(긴 변). A4를 190dpi쯤으로 본 크기로, 더 키워도 나아지지 않는다. */
    static final int BODY_SIZE = 2200;
    /** 큰 제목은 작게 줄여야 잘 읽힌다. */
    static final int TITLE_SIZE = 1000;

    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final int MAX_TEXT_BYTES = 4 * 1024 * 1024;
    private static final int MAX_RENDERED_BYTES = MAX_PAGES * (BODY_SIZE * BODY_SIZE + 100);
    /** 글자 배치: 크기가 다른 한 단짜리 글. */
    private static final String SINGLE_COLUMN = "4";
    /** 글자 배치: 한 덩어리로 된 글. */
    private static final String SINGLE_BLOCK = "6";

    private final OcrProperties properties;
    private final boolean available;

    TesseractOcrEngine(OcrProperties properties) {
        this.properties = properties;
        this.available = checkInstalled();
    }

    private boolean checkInstalled() {
        try {
            List<String> languages = new String(run(properties.tesseract(), new byte[0], MAX_TEXT_BYTES, "--list-langs"),
                    StandardCharsets.UTF_8).lines().map(String::strip).toList();
            if (languages.containsAll(List.of("kor", "osd"))) {
                return true;
            }
            log.warn("Tesseract has no Korean data (kor, osd): photos and scanned PDFs cannot be reviewed");
        } catch (IOException e) {
            log.warn("Tesseract is not installed: photos and scanned PDFs cannot be reviewed");
        }
        return false;
    }

    @Override
    public boolean available() {
        return available;
    }

    @Override
    public OcrResult read(byte[] content, DocumentFileType type) {
        if (!available) {
            throw new OcrUnavailableException("Tesseract is not installed");
        }
        try {
            List<GrayImage> pages = type == DocumentFileType.PDF ? render(content) : List.of(GrayImage.decode(content, BODY_SIZE));
            String title = "";
            List<TesseractText> bodies = new ArrayList<>();
            for (GrayImage page : pages) {
                GrayImage even = page.withEvenLight();
                GrayImage upright = even.turned(rotationOf(even)).straightened();
                if (bodies.isEmpty()) {
                    title = recognize(upright.fitTo(TITLE_SIZE), SINGLE_BLOCK).text();
                }
                bodies.add(recognize(upright, SINGLE_COLUMN));
            }
            TesseractText body = TesseractText.join(bodies);
            return new OcrResult(body.text(), body.confidence(), title);
        } catch (IOException e) {
            throw new OcrUnavailableException("Document could not be read: " + e.getMessage());
        }
    }

    private List<GrayImage> render(byte[] pdf) throws IOException {
        return GrayImage.fromPgm(run(properties.pdftoppm(), pdf, MAX_RENDERED_BYTES,
                "-gray", "-l", String.valueOf(MAX_PAGES), "-scale-to", String.valueOf(BODY_SIZE), "-"));
    }

    /** 방향 감지가 확신하면 그 각도로, 아니면 작게 줄여 네 방향으로 읽어 보고 정한다. */
    private int rotationOf(GrayImage page) throws IOException {
        OptionalInt sure = PageRotation.sure(orientation(page));
        if (sure.isPresent()) {
            return sure.getAsInt();
        }
        GrayImage small = page.fitTo(TITLE_SIZE);
        return PageRotation.mostReadable(degrees -> recognize(small.turned(degrees), SINGLE_BLOCK));
    }

    private String orientation(GrayImage page) {
        try {
            return tesseract(page, "--psm", "0", "-l", "osd", "-c", "min_characters_to_try=10");
        } catch (IOException e) {
            return ""; // 글자가 너무 적으면 방향을 알아내지 못하고 오류로 끝난다
        }
    }

    private TesseractText recognize(GrayImage page, String layout) throws IOException {
        return TesseractText.parse(tesseract(page, "--psm", layout, "--oem", "1", "-l", "kor", "tsv"));
    }

    private String tesseract(GrayImage page, String... options) throws IOException {
        String[] arguments = Stream.concat(Stream.of("stdin", "stdout"), Stream.of(options)).toArray(String[]::new);
        return new String(run(properties.tesseract(), page.toPgm(), MAX_TEXT_BYTES, arguments), StandardCharsets.UTF_8);
    }

    private byte[] run(String program, byte[] input, int maxOutputBytes, String... arguments) throws IOException {
        List<String> command = new ArrayList<>(properties.prefix());
        command.add(program);
        command.addAll(List.of(arguments));
        return ExternalProgram.run(command, input, maxOutputBytes, TIMEOUT);
    }
}
