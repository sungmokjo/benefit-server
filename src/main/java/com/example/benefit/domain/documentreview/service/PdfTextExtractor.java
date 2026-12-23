package com.example.benefit.domain.documentreview.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSDocument;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.filter.FilterFactory;
import org.apache.pdfbox.io.RandomAccessInputStream;
import org.apache.pdfbox.io.RandomAccessRead;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.io.RandomAccessReadView;
import org.apache.pdfbox.pdfparser.PDFParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * PDF의 글자 층을 읽는다. 회원이 올린 파일이라 쪽수·글자 수·시간과 압축을 푼 크기에 상한을 둔다.
 * <p>
 * 수십 KB짜리 PDF도 압축을 풀면 수 GB가 될 수 있고, 그러면 서버 메모리가 차서 다른 요청까지 실패한다. PDFBox에는 이를 막는 설정이 없어,
 * PDF 안의 데이터를 읽기 전에 먼저 버리면서 풀어 크기를 잰다. 메모리를 한꺼번에 여러 파일에 쓰지 않도록 한 번에 하나만 읽는다.
 */
final class PdfTextExtractor {

    static final int MAX_PAGES = 30;
    static final int MAX_CHARACTERS = 200_000;
    static final Duration MAX_TIME = Duration.ofSeconds(10);
    /** 데이터(스트림) 하나를 푼 크기. 이보다 큰 글꼴 파일은 건너뛰고 문자표로 글자를 읽는다. */
    static final int MAX_STREAM_BYTES = 8 * 1024 * 1024;
    /** 구조 정보(오브젝트·위치 목록)를 푼 크기의 합. 통째로 객체가 돼 메모리를 훨씬 더 쓰므로 작게 잡는다. */
    static final int MAX_STRUCTURE_BYTES = 4 * 1024 * 1024;
    /** 글꼴 문자표(CMap) 하나가 범위로 나타내는 글자 수. 한 줄로 수만 자를 나타낼 수 있어 따로 센다. */
    static final int MAX_MAPPED_CHARACTERS = 200_000;

    /** 글자를 읽을 때 쓰는 압축 방식. 나머지(JPEG 등)는 그림용이라 글자를 읽을 때 풀지 않는다. */
    private static final Set<COSName> TEXT_FILTERS = Set.of(
            COSName.FLATE_DECODE, COSName.FLATE_DECODE_ABBREVIATION, COSName.LZW_DECODE, COSName.LZW_DECODE_ABBREVIATION,
            COSName.ASCII85_DECODE, COSName.ASCII85_DECODE_ABBREVIATION, COSName.ASCII_HEX_DECODE,
            COSName.ASCII_HEX_DECODE_ABBREVIATION, COSName.RUN_LENGTH_DECODE, COSName.RUN_LENGTH_DECODE_ABBREVIATION,
            COSName.CRYPT);

    private static final Set<COSName> STRUCTURE_TYPES = Set.of(COSName.OBJ_STM, COSName.XREF);
    private static final String CMAP_RANGES = "beginbfrange";
    /** 문자표의 범위 한 줄: {@code <시작> <끝> <글자>} 또는 {@code <시작> <끝> [<글자> ...]}. */
    private static final Pattern CMAP_RANGE = Pattern.compile(
            "\\s*<([0-9A-Fa-f]{1,8})>\\s*<([0-9A-Fa-f]{1,8})>\\s*(?:<[0-9A-Fa-f\\s]*>|\\[[0-9A-Fa-f<>\\s]*])");
    private static final Pattern CMAP_RANGES_END = Pattern.compile("\\s*endbfrange");

    private static final Pattern OTHER_SPACE = Pattern.compile("[\\p{Zs}\\p{Cc}&&[^ \\t\\r\\n]]");

    private PdfTextExtractor() {
    }

    /**
     * @throws IOException      암호화·손상됐거나 상한을 넘는 PDF
     * @throws RuntimeException PDFBox가 읽지 못하는 PDF
     */
    static String extract(byte[] content) throws IOException {
        return extract(content, MAX_TIME);
    }

    static synchronized String extract(byte[] content, Duration maxTime) throws IOException {
        try (PDDocument document = new LimitedParser(content).parse()) {
            return plain(new LimitedStripper(maxTime).getText(document));
        } catch (OutOfMemoryError e) {
            // 위 상한으로 막지 못한 경우. 읽는 중이던 객체는 여기서 모두 놓아 준다.
            throw new IOException("PDF needs too much memory");
        }
    }

    /**
     * 띄어쓰기와 하이픈을 보통 글자로 바꾼다. 글꼴에 따라 줄바꿈 없는 공백(U+00A0)이나 빈 문자(U+0000), 줄바꿈용 하이픈(U+00AD)으로
     * 저장된 PDF가 있어, 그대로 두면 제목과 날짜를 찾지 못한다.
     */
    private static String plain(String text) {
        return OTHER_SPACE.matcher(text).replaceAll(" ").replace('\u00AD', '-');
    }

    /** 앞에서부터 정해진 쪽수만 읽고, 글자가 너무 많거나 오래 걸리면 멈춘다. */
    private static final class LimitedStripper extends PDFTextStripper {

        private final long startedAt = System.nanoTime();
        private final long maxNanos;
        private int characters;

        private LimitedStripper(Duration maxTime) {
            this.maxNanos = maxTime.toNanos();
            setEndPage(MAX_PAGES);
        }

        @Override
        protected void processOperator(Operator operator, List<COSBase> operands) throws IOException {
            if (System.nanoTime() - startedAt > maxNanos) {
                throw new IOException("PDF takes too long to read");
            }
            super.processOperator(operator, operands);
        }

        @Override
        protected void processTextPosition(TextPosition text) {
            if (++characters > MAX_CHARACTERS) {
                throw new IllegalStateException("PDF has too many characters");
            }
            super.processTextPosition(text);
        }
    }

    /** 파일에서 읽는 스트림을 모두 {@link LimitedStream}으로 만든다. */
    private static final class LimitedParser extends PDFParser {

        private LimitedParser(byte[] content) throws IOException {
            super(new RandomAccessReadBuffer(content));
            document = new LimitedDocument(this);
        }
    }

    private static final class LimitedDocument extends COSDocument {

        private final PDFParser parser;
        private long structureBytes;

        private LimitedDocument(PDFParser parser) {
            super(parser);
            this.parser = parser;
        }

        @Override
        public COSStream createCOSStream(COSDictionary dictionary, long startPosition, long streamLength) throws IOException {
            COSStream stream = new LimitedStream(this, parser.createRandomAccessReadView(startPosition, streamLength));
            dictionary.forEach(stream::setItem);
            stream.setKey(dictionary.getKey());
            return stream;
        }
    }

    /** 내용을 꺼낼 때마다 푼 크기를 먼저 잰다. */
    private static final class LimitedStream extends COSStream {

        private final LimitedDocument document;

        private LimitedStream(LimitedDocument document, RandomAccessReadView content) throws IOException {
            super(null, content);
            this.document = document;
        }

        @Override
        public InputStream createRawInputStream() throws IOException {
            long decoded = decodedSize();
            if (STRUCTURE_TYPES.contains(getCOSName(COSName.TYPE, COSName.PAGE))) {
                document.structureBytes += decoded;
                if (document.structureBytes > MAX_STRUCTURE_BYTES) {
                    throw new TooLargeException();
                }
            }
            return super.createRawInputStream();
        }

        @Override
        public RandomAccessRead createView() throws IOException {
            RandomAccessRead view = super.createView();
            requireSmallCharacterMap(new String(new RandomAccessInputStream(view).readAllBytes(), StandardCharsets.ISO_8859_1));
            view.seek(0);
            return view;
        }

        /** 글꼴 문자표면 범위가 나타내는 글자 수를 센다. 형식이 다르면 셀 수 없으므로 읽지 않는다. */
        private static void requireSmallCharacterMap(String content) throws IOException {
            Matcher range = CMAP_RANGE.matcher(content);
            Matcher end = CMAP_RANGES_END.matcher(content);
            long characters = 0;
            for (int start = content.indexOf(CMAP_RANGES); start >= 0; start = content.indexOf(CMAP_RANGES, start)) {
                start += CMAP_RANGES.length();
                while (range.region(start, content.length()).lookingAt()) {
                    characters += Math.max(0, Long.parseLong(range.group(2), 16) - Long.parseLong(range.group(1), 16) + 1);
                    start = range.end();
                }
                if (characters > MAX_MAPPED_CHARACTERS || !end.region(start, content.length()).lookingAt()) {
                    throw new TooLargeException();
                }
            }
        }

        /** 푼 크기. 상한을 넘으면 그 자리에서 멈춘다. */
        private long decodedSize() throws IOException {
            InputStream encoded = super.createRawInputStream();
            List<COSName> filters = filters();
            long size = 0;
            for (int i = 0; i < filters.size() && TEXT_FILTERS.contains(filters.get(i)); i++) {
                boolean last = i == filters.size() - 1;
                LimitedOutput decoded = new LimitedOutput(last ? null : new ByteArrayOutputStream());
                try {
                    FilterFactory.INSTANCE.getFilter(filters.get(i)).decode(encoded, decoded, this, i);
                } catch (TooLargeException e) {
                    throw e;
                } catch (IOException | RuntimeException e) {
                    // 깨졌거나 아직 암호화된 데이터. 실제로 읽을 때도 여기까지만 풀린다.
                }
                size = decoded.size;
                encoded = last ? null : new ByteArrayInputStream(decoded.buffer.toByteArray());
            }
            return size;
        }

        private List<COSName> filters() {
            COSBase filters = getFilters();
            if (filters instanceof COSName name) {
                return List.of(name);
            }
            return filters instanceof COSArray array
                    ? array.toList().stream().filter(COSName.class::isInstance).map(COSName.class::cast).toList()
                    : List.of();
        }
    }

    /** 크기를 재면서, 다음 압축 방식에 넘길 때만 내용을 모은다. */
    private static final class LimitedOutput extends OutputStream {

        private final ByteArrayOutputStream buffer;
        private long size;

        private LimitedOutput(ByteArrayOutputStream buffer) {
            this.buffer = buffer;
        }

        @Override
        public void write(int b) throws IOException {
            count(1);
            if (buffer != null) {
                buffer.write(b);
            }
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            count(length);
            if (buffer != null) {
                buffer.write(bytes, offset, length);
            }
        }

        private void count(int length) throws IOException {
            size += length;
            if (size > MAX_STREAM_BYTES) {
                throw new TooLargeException();
            }
        }
    }

    private static final class TooLargeException extends IOException {

        private TooLargeException() {
            super("PDF is too large when decompressed");
        }
    }
}
