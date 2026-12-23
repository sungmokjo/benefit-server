package com.example.benefit.domain.documentreview.ocr;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * 글자 인식에 넘기는 회색 그림(점 하나가 한 바이트, 0 검정 ~ 255 흰색). 책상 위에서 찍은 사진은 크기·그늘·기울기가 제각각이라
 * 그대로 넘기면 거의 읽히지 않아, 여기서 고르게 맞춘다.
 */
record GrayImage(int width, int height, byte[] pixels) {

    /** 이보다 큰 그림은 풀지 않는다. 몇 KB짜리 파일도 수억 점일 수 있다. */
    static final long MAX_SOURCE_PIXELS = 50_000_000L;
    /** 여러 번 나눠 그리는 JPEG는 푸는 동안 전체를 메모리에 두므로 더 작게 잡는다. */
    static final long MAX_MULTI_SCAN_PIXELS = 16_000_000L;

    private static final int WHITE = 255;
    /** 둘레 평균 밝기에 견준 밝기가 이보다 어두우면 검정, {@link #PAPER}보다 밝으면 흰색. */
    private static final double INK = 0.45;
    private static final double PAPER = 0.92;
    /** 바로잡는 기울기(도). 이보다 크게 기운 사진은 드물다. */
    private static final double MAX_SKEW = 10;
    private static final int MIN_INK_POINTS = 200;

    /**
     * JPEG·PNG를 읽는다. 긴 변이 longSide보다 크면 줄인다. 원본이 디스크에 남지 않게 메모리에서만 다루고,
     * 큰 그림이 메모리를 한꺼번에 쓰지 않게 한 번에 하나씩 푼다.
     *
     * @throws IOException 깨졌거나 너무 크거나 지원하지 않는 그림
     */
    static synchronized GrayImage decode(byte[] content, int longSide) throws IOException {
        // ImageIO.createImageInputStream은 임시 파일을 만들 수 있어 쓰지 않는다
        try (MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("Unknown image format");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                long limit = JpegScans.isMultiScan(content) ? MAX_MULTI_SCAN_PIXELS : MAX_SOURCE_PIXELS;
                if ((long) width * height > limit) {
                    throw new IOException("Image is too large: " + width + "x" + height);
                }
                int step = Math.max(1, Math.max(width, height) / longSide);
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return of(reader.read(0, param)).fitTo(longSide);
            } finally {
                reader.dispose();
            }
        } catch (RuntimeException | OutOfMemoryError e) {
            // 깨진 파일에서 ImageIO는 IOException이 아닌 예외도 던진다
            throw new IOException("Image could not be decoded: " + e.getClass().getSimpleName(), e);
        }
    }

    private static GrayImage of(BufferedImage image) {
        BufferedImage gray = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D graphics = gray.createGraphics();
        graphics.setColor(Color.WHITE); // 투명한 부분은 흰 종이로 본다
        graphics.fillRect(0, 0, gray.getWidth(), gray.getHeight());
        graphics.drawImage(image, 0, 0, null);
        graphics.dispose();
        return new GrayImage(gray.getWidth(), gray.getHeight(), ((DataBufferByte) gray.getRaster().getDataBuffer()).getData());
    }

    /** 이어 붙은 PGM(P5, 밝기 최대 255)을 차례로 읽는다. */
    static List<GrayImage> fromPgm(byte[] pgm) throws IOException {
        List<GrayImage> images = new ArrayList<>();
        int position = 0;
        while (position < pgm.length) {
            int[] header = new int[3];
            if (pgm.length - position < 2 || pgm[position] != 'P' || pgm[position + 1] != '5') {
                throw new IOException("Not a PGM image");
            }
            position += 2;
            for (int i = 0; i < header.length; i++) {
                while (position < pgm.length && Character.isWhitespace(pgm[position])) {
                    position++;
                }
                while (position < pgm.length && Character.isDigit(pgm[position])) {
                    header[i] = header[i] * 10 + pgm[position++] - '0';
                }
            }
            position++; // 머리글과 점 사이의 공백 하나
            long size = (long) header[0] * header[1];
            if (size <= 0 || header[2] != WHITE || size > pgm.length - position) {
                throw new IOException("Broken PGM image");
            }
            images.add(new GrayImage(header[0], header[1], Arrays.copyOfRange(pgm, position, position + (int) size)));
            position += (int) size;
        }
        return images;
    }

    byte[] toPgm() {
        ByteArrayOutputStream out = new ByteArrayOutputStream(pixels.length + 20);
        out.writeBytes(("P5\n" + width + " " + height + "\n255\n").getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(pixels);
        return out.toByteArray();
    }

    /** 긴 변이 longSide보다 크면 줄인다(줄어드는 칸의 평균 밝기). */
    GrayImage fitTo(int longSide) {
        double ratio = Math.max(width, height) / (double) longSide;
        if (ratio <= 1) {
            return this;
        }
        int newWidth = Math.max(1, (int) (width / ratio));
        int newHeight = Math.max(1, (int) (height / ratio));
        byte[] scaled = new byte[newWidth * newHeight];
        for (int y = 0; y < newHeight; y++) {
            int top = (int) ((long) y * height / newHeight);
            int bottom = Math.max(top + 1, (int) ((long) (y + 1) * height / newHeight));
            for (int x = 0; x < newWidth; x++) {
                int left = (int) ((long) x * width / newWidth);
                int right = Math.max(left + 1, (int) ((long) (x + 1) * width / newWidth));
                int sum = 0;
                for (int row = top; row < bottom; row++) {
                    for (int column = left; column < right; column++) {
                        sum += pixels[row * width + column] & 0xFF;
                    }
                }
                scaled[y * newWidth + x] = (byte) (sum / ((bottom - top) * (right - left)));
            }
        }
        return new GrayImage(newWidth, newHeight, scaled);
    }

    /** 둘레 밝기에 견줘 밝기를 다시 매긴다. 그늘진 사진이나 누런 종이에서도 바탕은 희게, 글자는 검게 된다. */
    GrayImage withEvenLight() {
        int radius = Math.max(15, Math.max(width, height) / 40);
        long[] columns = new long[width]; // 열마다 위아래 radius줄의 밝기 합
        for (int y = 0; y < Math.min(radius, height); y++) {
            for (int x = 0; x < width; x++) {
                columns[x] += pixels[y * width + x] & 0xFF;
            }
        }
        byte[] even = new byte[pixels.length];
        for (int y = 0; y < height; y++) {
            int entering = y + radius;
            int leaving = y - radius - 1;
            for (int x = 0; x < width; x++) {
                columns[x] += (entering < height ? pixels[entering * width + x] & 0xFF : 0)
                        - (leaving >= 0 ? pixels[leaving * width + x] & 0xFF : 0);
            }
            int rows = Math.min(height - 1, entering) - Math.max(0, y - radius) + 1;
            long sum = 0;
            for (int x = 0; x < Math.min(radius, width); x++) {
                sum += columns[x];
            }
            for (int x = 0; x < width; x++) {
                sum += (x + radius < width ? columns[x + radius] : 0) - (x - radius - 1 >= 0 ? columns[x - radius - 1] : 0);
                int cells = rows * (Math.min(width - 1, x + radius) - Math.max(0, x - radius) + 1);
                double brightness = (pixels[y * width + x] & 0xFF) / Math.max(1.0, sum / (double) cells);
                even[y * width + x] = (byte) Math.clamp((long) ((brightness - INK) / (PAPER - INK) * WHITE), 0, WHITE);
            }
        }
        return new GrayImage(width, height, even);
    }

    /** 시계 방향으로 0·90·180·270도 돌린다. */
    GrayImage turned(int degrees) {
        if (degrees % 360 == 0) {
            return this;
        }
        boolean sideways = degrees % 180 != 0;
        int newWidth = sideways ? height : width;
        int newHeight = sideways ? width : height;
        byte[] turned = new byte[pixels.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int target = switch (degrees) {
                    case 90 -> x * newWidth + (height - 1 - y);
                    case 180 -> (height - 1 - y) * newWidth + (width - 1 - x);
                    case 270 -> (width - 1 - x) * newWidth + y;
                    default -> throw new IllegalArgumentException("degrees: " + degrees);
                };
                turned[target] = pixels[y * width + x];
            }
        }
        return new GrayImage(newWidth, newHeight, turned);
    }

    /** 조금 기운 글줄을 수평으로 맞춘다. {@link #withEvenLight()}를 거친 그림이어야 한다. */
    GrayImage straightened() {
        double skew = skew();
        if (Math.abs(skew) < 0.15) {
            return this;
        }
        double sin = Math.sin(Math.toRadians(skew));
        double cos = Math.cos(Math.toRadians(skew));
        double centerX = width / 2.0;
        double centerY = height / 2.0;
        byte[] straight = new byte[pixels.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double fromX = centerX + (x - centerX) * cos - (y - centerY) * sin;
                double fromY = centerY + (x - centerX) * sin + (y - centerY) * cos;
                straight[y * width + x] = (byte) Math.round(sample(fromX, fromY));
            }
        }
        return new GrayImage(width, height, straight);
    }

    /** 네 점 사이를 이은 밝기. 그림 밖은 흰색. */
    private double sample(double x, double y) {
        int left = (int) Math.floor(x);
        int top = (int) Math.floor(y);
        double right = x - left;
        double bottom = y - top;
        return (at(left, top) * (1 - right) + at(left + 1, top) * right) * (1 - bottom)
                + (at(left, top + 1) * (1 - right) + at(left + 1, top + 1) * right) * bottom;
    }

    private int at(int x, int y) {
        return x < 0 || y < 0 || x >= width || y >= height ? WHITE : pixels[y * width + x] & 0xFF;
    }

    /** 글줄과 줄 사이가 가장 또렷하게 나뉘는 각도(도). 글자가 거의 없으면 0. */
    private double skew() {
        int step = Math.max(1, Math.max(width, height) / 1000);
        int[] xs = new int[(width / step + 1) * (height / step + 1)];
        int[] ys = new int[xs.length];
        int count = 0;
        // 가장자리에는 책상이나 그림자가 찍히기 쉬워 뺀다
        for (int y = height / 20; y < height - height / 20; y += step) {
            for (int x = width / 10; x < width - width / 10; x += step) {
                if ((pixels[y * width + x] & 0xFF) < 110) {
                    xs[count] = x / step;
                    ys[count++] = y / step;
                }
            }
        }
        if (count < MIN_INK_POINTS) {
            return 0;
        }
        int margin = width / step + 1; // 돌리면 줄이 그림 위아래로 벗어난다
        int[] rows = new int[height / step + 1 + 2 * margin];
        double rough = sharpest(xs, ys, count, rows, margin, -MAX_SKEW, MAX_SKEW, 0.5);
        return sharpest(xs, ys, count, rows, margin, rough - 0.5, rough + 0.5, 0.1);
    }

    private static double sharpest(int[] xs, int[] ys, int count, int[] rows, int margin, double from, double to, double step) {
        double best = 0;
        double bestScore = -1;
        for (int i = 0; from + i * step <= to + 1e-9; i++) {
            double angle = from + i * step;
            double score = sharpness(xs, ys, count, rows, margin, angle);
            if (score > bestScore) {
                bestScore = score;
                best = angle;
            }
        }
        return best;
    }

    /** 그 각도로 눕힌 줄마다 검은 점을 세어, 이웃한 줄과 차이가 클수록 높은 점수. */
    private static double sharpness(int[] xs, int[] ys, int count, int[] rows, int margin, double angle) {
        Arrays.fill(rows, 0);
        double sin = Math.sin(Math.toRadians(angle));
        double cos = Math.cos(Math.toRadians(angle));
        for (int i = 0; i < count; i++) {
            rows[(int) (ys[i] * cos - xs[i] * sin) + margin]++;
        }
        double score = 0;
        for (int i = 1; i < rows.length; i++) {
            double difference = rows[i] - rows[i - 1];
            score += difference * difference;
        }
        return score;
    }
}
