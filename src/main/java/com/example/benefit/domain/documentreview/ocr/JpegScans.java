package com.example.benefit.domain.documentreview.ocr;

/** JPEG가 한 번에 그려지는지, 여러 번 나눠(프로그레시브 등) 그려지는지 본다. 앞부분의 표시(마커)만 읽는다. */
final class JpegScans {

    private static final int MARKER = 0xFF;
    private static final int START_OF_IMAGE = 0xD8;
    private static final int START_OF_SCAN = 0xDA;

    private JpegScans() {
    }

    /** JPEG가 아니면 false. 구조를 알 수 없는 JPEG는 여러 번 그리는 것으로 본다. */
    static boolean isMultiScan(byte[] content) {
        if (content.length < 2 || at(content, 0) != MARKER || at(content, 1) != START_OF_IMAGE) {
            return false;
        }
        int components = 0;
        int position = 2;
        while (position + 9 < content.length && at(content, position) == MARKER) {
            int marker = at(content, position + 1);
            if (marker == MARKER) { // 채움 바이트
                position++;
                continue;
            }
            if (marker == START_OF_SCAN) {
                return components == 0 || at(content, position + 4) < components;
            }
            if (isFrame(marker)) {
                if (isProgressive(marker)) {
                    return true;
                }
                components = at(content, position + 9);
            }
            position += 2 + (at(content, position + 2) << 8 | at(content, position + 3));
        }
        return true;
    }

    /** SOF0~SOF15. 그 사이의 DHT(C4)·JPG(C8)·DAC(CC)는 뺀다. */
    private static boolean isFrame(int marker) {
        return marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
    }

    private static boolean isProgressive(int marker) {
        return (marker & 0b11) == 0b10;
    }

    private static int at(byte[] content, int index) {
        return content[index] & 0xFF;
    }
}
