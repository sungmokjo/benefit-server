package com.example.benefit.domain.documentreview.ocr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.PrintStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** 어느 PC에나 있는 프로그램으로, 이 테스트를 돌리는 자바를 따로 띄워 확인한다. */
class ExternalProgramTest {

    private static final Duration ENOUGH = Duration.ofSeconds(20);

    @Test
    void 입력을_주고_출력을_받는다() throws IOException {
        byte[] input = new byte[300_000]; // 파이프 버퍼보다 크다
        Arrays.fill(input, (byte) 7);

        assertThat(ExternalProgram.run(program("echo"), input, input.length, ENOUGH)).isEqualTo(input);
    }

    @Test
    void 서버의_환경_변수는_넘기지_않는다() throws IOException {
        String output = new String(ExternalProgram.run(program("env"), new byte[0], 10_000, ENOUGH), StandardCharsets.UTF_8);

        Set<String> withheld = new TreeSet<>(System.getenv().keySet());
        withheld.removeIf(name -> Set.of("PATH", "SYSTEMROOT", "TESSDATA_PREFIX", "OMP_THREAD_LIMIT").contains(name.toUpperCase()));
        assertThat(withheld).isNotEmpty();
        assertThat(output.lines()).contains("OMP_THREAD_LIMIT").doesNotContainAnyElementsOf(withheld);
    }

    @Test
    void 실패하거나_출력이_너무_많거나_없는_프로그램이면_IOException이다() {
        assertThatThrownBy(() -> ExternalProgram.run(program("fail"), new byte[0], 100, ENOUGH))
                .isInstanceOf(IOException.class).hasMessageContaining("fail");
        assertThatThrownBy(() -> ExternalProgram.run(program("echo"), new byte[101], 100, ENOUGH)).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> ExternalProgram.run(List.of("no-such-program-588"), new byte[0], 100, ENOUGH))
                .isInstanceOf(IOException.class);
    }

    @Test
    void 끝나지_않는_프로그램은_정한_시간에_끊는다() {
        long started = System.nanoTime();

        assertThatThrownBy(() -> ExternalProgram.run(program("sleep"), new byte[0], 100, Duration.ofMillis(300)))
                .isInstanceOf(IOException.class).hasMessageContaining("longer than");

        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(10));
    }

    private static List<String> program(String what) {
        try {
            String java = ProcessHandle.current().info().command().orElseThrow();
            String classes = Path.of(ExternalProgramTest.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
            return List.of(java, "-Xshare:auto", "-cp", classes, Program.class.getName(), what);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    static final class Program {

        public static void main(String[] args) throws Exception {
            switch (args[0]) {
                case "echo" -> System.in.transferTo(System.out);
                case "env" -> new PrintStream(System.out, true, StandardCharsets.UTF_8)
                        .println(String.join("\n", System.getenv().keySet()));
                case "sleep" -> Thread.sleep(30_000);
                default -> System.exit(3);
            }
            System.out.flush();
        }
    }
}
