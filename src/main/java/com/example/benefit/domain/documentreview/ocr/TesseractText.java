package com.example.benefit.domain.documentreview.ocr;

import java.util.List;

/**
 * Tesseract가 읽은 글. 신뢰도는 글자 수로 가중한 합이라 쪽끼리 더할 수 있다.
 *
 * @param confidenceSum 글자마다의 신뢰도(0~1)를 더한 값
 */
record TesseractText(String text, double confidenceSum, int characters) {

    /** 낱말 사이가 줄 높이의 이 비율보다 좁으면 붙여 쓴다. Tesseract는 한글 한 낱말을 글자마다 띄워 내놓곤 한다. */
    private static final double WORD_GAP = 0.3;

    private static final int LEVEL = 0;
    private static final int LEFT = 6;
    private static final int WIDTH = 8;
    private static final int HEIGHT = 9;
    private static final int CONFIDENCE = 10;
    private static final int TEXT = 11;
    private static final String LINE = "4";
    private static final String WORD = "5";

    /** TSV 출력(줄·낱말마다 위치와 신뢰도)에서 줄과 띄어쓰기를 되살린다. */
    static TesseractText parse(String tsv) {
        StringBuilder text = new StringBuilder();
        double confidenceSum = 0;
        int characters = 0;
        int lineHeight = 1;
        int right = -1;
        for (String row : tsv.split("\\R")) {
            String[] cells = row.split("\t", -1);
            if (cells.length <= TEXT) {
                continue;
            }
            if (LINE.equals(cells[LEVEL])) {
                lineHeight = Math.max(1, Integer.parseInt(cells[HEIGHT]));
                right = -1;
                continue;
            }
            String word = cells[TEXT].strip();
            if (!WORD.equals(cells[LEVEL]) || word.isEmpty()) {
                continue;
            }
            int left = Integer.parseInt(cells[LEFT]);
            if (right < 0) {
                text.append(text.isEmpty() ? "" : "\n");
            } else if (left - right > lineHeight * WORD_GAP) {
                text.append(' ');
            }
            text.append(word);
            right = left + Integer.parseInt(cells[WIDTH]);
            confidenceSum += Math.max(0, Double.parseDouble(cells[CONFIDENCE])) / 100 * word.length();
            characters += word.length();
        }
        return new TesseractText(text.toString(), confidenceSum, characters);
    }

    static TesseractText join(List<TesseractText> pages) {
        return new TesseractText(String.join("\n", pages.stream().map(TesseractText::text).filter(text -> !text.isEmpty()).toList()),
                pages.stream().mapToDouble(TesseractText::confidenceSum).sum(),
                pages.stream().mapToInt(TesseractText::characters).sum());
    }

    /** 평균 신뢰도(0~1). 읽은 글자가 없으면 0. */
    double confidence() {
        return characters == 0 ? 0 : confidenceSum / characters;
    }
}
