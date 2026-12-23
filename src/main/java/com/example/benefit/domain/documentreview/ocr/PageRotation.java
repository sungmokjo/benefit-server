package com.example.benefit.domain.documentreview.ocr;

import java.io.IOException;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 옆으로 눕거나 뒤집힌 쪽을 바로 세우려면 시계 방향으로 몇 도 돌려야 하는지 정한다. */
final class PageRotation {

    /**
     * 방향 감지의 확신이 이보다 낮으면 믿지 않는다. 글자가 적은 서류는 바로 선 쪽도 뒤집혔다고 답하는데(확신 0.2쯤),
     * 그대로 돌리면 멀쩡한 사진을 못 읽게 된다.
     */
    static final double MIN_CONFIDENCE = 5;

    private static final Pattern ROTATE = Pattern.compile("(?m)^Rotate: (0|90|180|270)\\s*$");
    private static final Pattern CONFIDENCE = Pattern.compile("(?m)^Orientation confidence: ([0-9.]+)\\s*$");

    private PageRotation() {
    }

    /** Tesseract 방향 감지 결과에서 확신하는 각도. 확신이 낮거나 결과가 없으면 빈 값. */
    static OptionalInt sure(String osd) {
        Matcher rotate = ROTATE.matcher(osd);
        Matcher confidence = CONFIDENCE.matcher(osd);
        if (!rotate.find() || !confidence.find() || Double.parseDouble(confidence.group(1)) < MIN_CONFIDENCE) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(Integer.parseInt(rotate.group(1)));
    }

    /** 네 방향으로 읽어 보고 신뢰도가 가장 높은 각도. 어느 쪽으로도 읽히지 않으면 0. */
    static int mostReadable(Reading reading) throws IOException {
        int best = 0;
        double bestConfidence = 0;
        for (int degrees = 0; degrees < 360; degrees += 90) {
            double confidence = reading.at(degrees).confidence();
            if (confidence > bestConfidence) {
                best = degrees;
                bestConfidence = confidence;
            }
        }
        return best;
    }

    /** 쪽을 시계 방향으로 돌려서 읽은 글. */
    @FunctionalInterface
    interface Reading {
        TesseractText at(int degrees) throws IOException;
    }
}
