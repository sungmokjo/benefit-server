package com.example.benefit.domain.documentreview.ocr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class GrayImageTest {

    @Test
    void 큰_그림은_긴_변을_줄여_읽고_투명한_곳은_흰_종이로_본다() throws IOException {
        BufferedImage image = new BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        graphics.fillRect(0, 0, 200, 200);
        graphics.dispose();

        GrayImage gray = GrayImage.decode(ImageSamples.png(image), 100);

        assertThat(List.of(gray.width(), gray.height())).containsExactly(100, 50);
        assertThat(brightness(gray, 25, 25)).isZero();
        assertThat(brightness(gray, 75, 25)).isEqualTo(255);
    }

    @Test
    void 작은_파일이라도_점이_너무_많은_그림은_풀지_않는다() {
        byte[] png = ImageSamples.png(new BufferedImage(10, 10, BufferedImage.TYPE_BYTE_GRAY));
        ByteBuffer.wrap(png).putInt(16, 30_000).putInt(20, 30_000); // 머리글의 가로·세로만 바꾼다

        assertThatThrownBy(() -> GrayImage.decode(png, 100)).isInstanceOf(IOException.class);
    }

    @Test
    void 깨졌거나_그림이_아니면_IOException이다() {
        byte[] png = ImageSamples.png(new BufferedImage(50, 50, BufferedImage.TYPE_INT_RGB));

        assertThatThrownBy(() -> GrayImage.decode(Arrays.copyOf(png, 40), 100)).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> GrayImage.decode("그림이 아님".getBytes(), 100)).isInstanceOf(IOException.class);
    }

    @Test
    void PGM을_여러_장_이어_읽고_다시_쓴다() throws IOException {
        GrayImage first = new GrayImage(2, 1, new byte[] {0, (byte) 255});
        GrayImage second = new GrayImage(1, 3, new byte[] {10, 32, 13});
        byte[] pages = ByteBuffer.allocate(first.toPgm().length + second.toPgm().length)
                .put(first.toPgm()).put(second.toPgm()).array();

        List<GrayImage> read = GrayImage.fromPgm(pages);

        assertThat(read).hasSize(2);
        assertThat(read.get(0).pixels()).containsExactly(0, 255);
        assertThat(List.of(read.get(1).width(), read.get(1).height())).containsExactly(1, 3);
        assertThat(read.get(1).pixels()).containsExactly(10, 32, 13);
        assertThatThrownBy(() -> GrayImage.fromPgm(Arrays.copyOf(pages, pages.length - 1))).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> GrayImage.fromPgm("P6 1 1 255 ".getBytes())).isInstanceOf(IOException.class);
    }

    @Test
    void 시계_방향으로_돌린다() {
        GrayImage image = new GrayImage(2, 3, new byte[] {1, 2, 3, 4, 5, 6});

        assertThat(image.turned(0)).isSameAs(image);
        assertThat(image.turned(90).width()).isEqualTo(3);
        assertThat(image.turned(90).pixels()).containsExactly(5, 3, 1, 6, 4, 2);
        assertThat(image.turned(180).pixels()).containsExactly(6, 5, 4, 3, 2, 1);
        assertThat(image.turned(270).pixels()).containsExactly(2, 4, 6, 1, 3, 5);
    }

    @Test
    void 그늘진_종이에서도_바탕은_희게_글자는_검게_한다() {
        int size = 200;
        byte[] pixels = new byte[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int paper = 230 - x * 150 / size; // 오른쪽으로 갈수록 어둡다
                pixels[y * size + x] = (byte) (y % 20 < 3 ? paper / 4 : paper);
            }
        }

        GrayImage even = new GrayImage(size, size, pixels).withEvenLight();

        for (int x : new int[] {20, 100, 180}) {
            assertThat(brightness(even, x, 110)).as("바탕 x=%d", x).isGreaterThan(240);
            assertThat(brightness(even, x, 101)).as("글자 x=%d", x).isLessThan(15);
        }
    }

    @Test
    void 조금_기운_글줄을_수평으로_맞춘다() {
        BufferedImage page = new BufferedImage(800, 1000, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D graphics = page.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 800, 1000);
        graphics.rotate(Math.toRadians(4), 400, 500);
        graphics.setColor(Color.BLACK);
        for (int y = 200; y <= 800; y += 100) {
            graphics.fillRect(150, y, 500, 10);
        }
        graphics.dispose();
        GrayImage tilted = new GrayImage(800, 1000, (byte[]) page.getRaster().getDataElements(0, 0, 800, 1000, null));

        GrayImage straight = tilted.straightened();

        assertThat(lineHeightDifference(tilted)).isGreaterThan(20);
        assertThat(lineHeightDifference(straight)).isLessThan(3);
    }

    /** 가운데 글줄이 왼쪽과 오른쪽에서 몇 점이나 어긋나는지. */
    private static int lineHeightDifference(GrayImage image) {
        return Math.abs(firstInkBelow(image, 220, 470) - firstInkBelow(image, 580, 470));
    }

    private static int firstInkBelow(GrayImage image, int x, int from) {
        int y = from;
        while (brightness(image, x, y) < 128) {
            y++; // 글줄 안에서 시작했으면 빠져나온다
        }
        while (brightness(image, x, y) >= 128) {
            y++;
        }
        return y;
    }

    private static int brightness(GrayImage image, int x, int y) {
        return image.pixels()[y * image.width() + x] & 0xFF;
    }
}
