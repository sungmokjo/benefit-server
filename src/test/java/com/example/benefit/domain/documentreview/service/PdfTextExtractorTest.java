package com.example.benefit.domain.documentreview.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Timeout;

/** 회원이 올린 PDF가 서버 메모리나 시간을 다 쓰지 못하는지 본다. 압축 폭탄은 풀면 300MB라, 막지 못하면 메모리가 부족해지거나 오래 걸린다. */
@Timeout(20)
class PdfTextExtractorTest {

    private static final int BOMB_BYTES = 300 * 1024 * 1024;
    private static final String FONT = "<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>";
    private static final String CATALOG = "<</Type/Catalog/Pages 2 0 R>>";
    private static final String NO_PAGES = "<</Type/Pages/Kids[]/Count 0>>";

    @Test
    void 압축해_저장하거나_열람용으로_암호화한_PDF도_읽는다() throws IOException {
        byte[] pdf = pages(2);

        assertThat(PdfTextExtractor.extract(pdf)).contains("page 1", "page 2");
        assertThat(PdfTextExtractor.extract(encrypted(pdf))).contains("page 1", "page 2");
    }

    @Test
    void 정해진_쪽수까지만_읽는다() throws IOException {
        assertThat(PdfTextExtractor.extract(pages(PdfTextExtractor.MAX_PAGES + 1)))
                .contains("page " + PdfTextExtractor.MAX_PAGES)
                .doesNotContain("page " + (PdfTextExtractor.MAX_PAGES + 1));
    }

    @Test
    void 글자가_너무_많으면_읽지_않는다() throws IOException {
        byte[] pdf = page(deflate("BT /F1 1 Tf ", "(AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA)Tj ", 400_000), "/FlateDecode");

        assertThatThrownBy(() -> PdfTextExtractor.extract(pdf)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 압축을_풀면_아주_커지는_쪽은_건너뛴다() throws IOException {
        byte[] text = page(deflate("BT /F1 1 Tf ", "(AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA)Tj ", BOMB_BYTES), "/FlateDecode");
        byte[] array = page(deflate("[", "1.1 ", BOMB_BYTES), "/FlateDecode");

        assertThat(PdfTextExtractor.extract(text)).isBlank();
        assertThat(PdfTextExtractor.extract(array)).isBlank();
        assertThat(PdfTextExtractor.extract(encrypted(text))).isBlank();
    }

    @Test
    void 압축을_풀면_아주_커지는_구조_정보는_읽지_않는다() throws IOException {
        byte[] data = deflate(objects(CATALOG, NO_PAGES), " ", BOMB_BYTES);

        assertThatThrownBy(() -> PdfTextExtractor.extract(objectStream(data, "/FlateDecode"))).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> PdfTextExtractor.extract(
                objectStream((HexFormat.of().formatHex(data) + ">").getBytes(), "[/ASCIIHexDecode/FlateDecode]")))
                .isInstanceOf(IOException.class);
        assertThat(PdfTextExtractor.extract(objectStream(deflate(objects(CATALOG, NO_PAGES), " ", 10), "/FlateDecode"))).isBlank();
    }

    @Test
    void 글꼴_문자표_범위가_너무_크면_문자표를_쓰지_않는다() throws IOException {
        StringBuilder ranges = new StringBuilder();
        for (int i = 0; i < 3_000; i++) {
            ranges.append(String.format("<%04X0000> <%04XFFFF> <0041>%n", i, i));
        }

        assertThat(PdfTextExtractor.extract(withCharacterMap("<0041> <0042> <0058>"))).contains("XY");
        assertThat(PdfTextExtractor.extract(withCharacterMap(ranges.toString()))).doesNotContain("XY");
        assertThat(PdfTextExtractor.extract(withCharacterMap("<0041> <0042> <0058> %"))).as("셀 수 없는 형식").doesNotContain("XY");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0000", "00A0", "3000", "2003"})
    void 띄어쓰기가_특수한_공백_문자인_PDF는_보통_띄어쓰기로_읽는다(String space) throws IOException {
        byte[] pdf = withCharacterMap("<0001> <0001> <" + space + ">\n<0002> <0002> <0041>", "000200010002");

        assertThat(PdfTextExtractor.extract(pdf).strip()).isEqualTo("A A");
    }

    @Test
    void 하이픈이_줄바꿈용_하이픈인_PDF는_보통_하이픈으로_읽는다() throws IOException {
        byte[] pdf = withCharacterMap("<0001> <0001> <00AD>\n<0002> <0002> <0041>", "000200010002");

        assertThat(PdfTextExtractor.extract(pdf).strip()).isEqualTo("A-A");
    }

    @Test
    void 오래_걸리면_멈춘다() throws IOException {
        // 폼이 다음 폼을 열 번씩 부르기를 40단계. 끝까지 그리면 10의 39제곱 번이다.
        List<byte[]> objects = new ArrayList<>(List.of(
                CATALOG.getBytes(),
                "<</Type/Pages/Kids[3 0 R]/Count 1>>".getBytes(),
                "<</Type/Page/Parent 2 0 R/MediaBox[0 0 9 9]/Resources<</XObject<</X 5 0 R>>>>/Contents 4 0 R>>".getBytes(),
                stream("", null, "/X Do ".getBytes())));
        for (int i = 0; i < 40; i++) {
            String next = i == 39 ? "" : "/Resources<</XObject<</X " + (6 + i) + " 0 R>>>>";
            objects.add(stream("/Type/XObject/Subtype/Form/BBox[0 0 9 9]" + next, null, (i == 39 ? "q Q " : "/X Do ".repeat(10)).getBytes()));
        }
        byte[] pdf = file(objects);

        long startedAt = System.nanoTime();
        PdfTextExtractor.extract(pdf, Duration.ofMillis(300));

        assertThat(Duration.ofNanos(System.nanoTime() - startedAt)).isLessThan(Duration.ofSeconds(5));
    }

    // ---- PDF 만들기 ----

    /** 쪽마다 "page N"을 쓴 PDF. */
    private static byte[] pages(int count) throws IOException {
        try (PDDocument document = new PDDocument()) {
            for (int i = 1; i <= count; i++) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    content.newLineAtOffset(50, 700);
                    content.showText("page " + i);
                    content.endText();
                }
            }
            return saved(document);
        }
    }

    /** 비밀번호 없이 열리지만 내용이 암호화된 PDF(편집 제한). */
    private static byte[] encrypted(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            StandardProtectionPolicy policy = new StandardProtectionPolicy("owner", "", new AccessPermission());
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            return saved(document);
        }
    }

    private static byte[] saved(PDDocument document) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        document.save(out);
        return out.toByteArray();
    }

    /** head 뒤에 unit을 되풀이해 length바이트쯤 되게 한 뒤 압축한 데이터. */
    private static byte[] deflate(String head, String unit, int length) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(out, new Deflater(Deflater.BEST_SPEED))) {
            deflater.write(head.getBytes());
            byte[] block = unit.repeat(Math.max(1, Math.min(length, 1 << 20) / unit.length())).getBytes();
            for (long written = 0; written < length; written += block.length) {
                deflater.write(block);
            }
        }
        return out.toByteArray();
    }

    private static byte[] page(byte[] content, String filter) throws IOException {
        return file(List.of(
                CATALOG.getBytes(),
                "<</Type/Pages/Kids[3 0 R]/Count 1>>".getBytes(),
                ("<</Type/Page/Parent 2 0 R/MediaBox[0 0 9 9]/Resources<</Font<</F1 " + FONT + ">>>>/Contents 4 0 R>>").getBytes(),
                stream("", filter, content)));
    }

    /** 글자 코드 0x0041, 0x0042를 쓴 쪽. 어떤 글자인지는 문자표의 bfrange로만 알 수 있다. */
    private static byte[] withCharacterMap(String ranges) throws IOException {
        return withCharacterMap(ranges, "00410042");
    }

    /** @param codes 쪽에 쓴 글자 코드(16진수 네 자리씩) */
    private static byte[] withCharacterMap(String ranges, String codes) throws IOException {
        String cmap = "/CIDInit /ProcSet findresource begin 12 dict begin begincmap /CMapName /A def\n"
                + "1 begincodespacerange <0000> <FFFF> endcodespacerange\n"
                + "3000 beginbfrange\n" + ranges + "\nendbfrange\nendcmap end end";
        String font = "<</Type/Font/Subtype/Type0/BaseFont/A/Encoding/Identity-H/ToUnicode 5 0 R/DescendantFonts[<</Type/Font"
                + "/Subtype/CIDFontType2/BaseFont/A/CIDSystemInfo<</Registry(Adobe)/Ordering(Identity)/Supplement 0>>"
                + "/FontDescriptor<</Type/FontDescriptor/FontName/A/Flags 4>>>>]>>";
        return file(List.of(
                CATALOG.getBytes(),
                "<</Type/Pages/Kids[3 0 R]/Count 1>>".getBytes(),
                ("<</Type/Page/Parent 2 0 R/MediaBox[0 0 99 99]/Resources<</Font<</F1 " + font + ">>>>/Contents 4 0 R>>").getBytes(),
                stream("", null, ("BT /F1 12 Tf 10 10 Td <" + codes + "> Tj ET").getBytes()),
                stream("", "/FlateDecode", deflate(cmap, " ", 1))));
    }

    private static byte[] stream(String entries, String filter, byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(("<<" + entries + "/Length " + data.length + (filter == null ? "" : "/Filter" + filter) + ">>stream\n").getBytes());
        out.write(data);
        out.write("\nendstream".getBytes());
        return out.toByteArray();
    }

    private static byte[] file(List<byte[]> objects) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("%PDF-1.4\n".getBytes());
        StringBuilder xref = new StringBuilder("xref\n0 " + (objects.size() + 1) + "\n0000000000 65535 f \n");
        for (int i = 0; i < objects.size(); i++) {
            xref.append(String.format("%010d 00000 n %n", out.size()).replace("\r\n", "\n"));
            writeObject(out, i + 1, objects.get(i));
        }
        int xrefAt = out.size();
        out.write((xref + "trailer<</Size " + (objects.size() + 1) + "/Root 1 0 R>>\nstartxref\n" + xrefAt + "\n%%EOF").getBytes());
        return out.toByteArray();
    }

    /** 오브젝트 스트림에 넣을 내용: "번호 위치" 목록 뒤에 1번(Catalog)과 2번(Pages). */
    private static String objects(String first, String second) {
        return "1 0 2 " + (first.length() + 1) + " " + first + " " + second + " ";
    }

    /** 1·2번 객체가 3번 오브젝트 스트림 안에 있고 위치 목록도 스트림(4번)인 PDF. */
    private static byte[] objectStream(byte[] data, String filter) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("%PDF-1.5\n".getBytes());
        int objectsAt = out.size();
        writeObject(out, 3, stream("/Type/ObjStm/N 2/First " + objects(CATALOG, "").indexOf("<<"), filter, data));
        int xrefAt = out.size();
        ByteArrayOutputStream rows = new ByteArrayOutputStream();
        for (int[] row : new int[][] {{0, 0, 255}, {2, 3, 0}, {2, 3, 1}, {1, objectsAt, 0}, {1, xrefAt, 0}}) {
            rows.write(row[0]);
            for (int shift = 24; shift >= 0; shift -= 8) {
                rows.write(row[1] >> shift);
            }
            rows.write(row[2]);
        }
        writeObject(out, 4, stream("/Type/XRef/Size 5/W[1 4 1]/Root 1 0 R", null, rows.toByteArray()));
        out.write(("startxref\n" + xrefAt + "\n%%EOF").getBytes());
        return out.toByteArray();
    }

    private static void writeObject(ByteArrayOutputStream out, int number, byte[] body) throws IOException {
        out.write((number + " 0 obj").getBytes());
        out.write(body);
        out.write("\nendobj\n".getBytes());
    }
}
