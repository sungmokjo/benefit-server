package com.example.benefit.domain.documentreview.ocr;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 서버에 설치된 프로그램을 따로 실행해 표준 입력으로 데이터를 주고 표준 출력을 받는다. 파일을 만들지 않는다.
 * 회원이 올린 파일을 다루므로 시간과 출력 크기를 제한하고, 서버의 환경 변수(DB 비밀번호·API 키)는 넘기지 않는다.
 */
final class ExternalProgram {

    /** 프로그램을 찾고 실행하는 데 필요한 것만 넘긴다. */
    private static final Set<String> PASSED_VARIABLES = Set.of("PATH", "Path", "SystemRoot", "TESSDATA_PREFIX");

    private ExternalProgram() {
    }

    /**
     * @throws IOException 프로그램이 없거나, 오류로 끝나거나, 제한을 넘긴 경우
     */
    static byte[] run(List<String> command, byte[] input, int maxOutputBytes, Duration timeout) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD);
        builder.environment().keySet().retainAll(PASSED_VARIABLES);
        // Tesseract가 코어마다 스레드를 띄우면 작은 서버에서 오히려 느리다
        builder.environment().put("OMP_THREAD_LIMIT", "1");
        Process process = builder.start();
        try {
            // 입력과 출력을 동시에 다루지 않으면 양쪽 버퍼가 차서 서로 기다린다
            Thread.ofVirtual().start(() -> write(process, input));
            FutureTask<byte[]> output = new FutureTask<>(() -> readAtMost(process.getInputStream(), maxOutputBytes));
            Thread.ofVirtual().start(output);
            byte[] result = output.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!process.waitFor(1, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IOException("Program failed: " + String.join(" ", command));
            }
            return result;
        } catch (TimeoutException e) {
            throw new IOException("Program took longer than " + timeout.toSeconds() + "s");
        } catch (ExecutionException e) {
            throw new IOException("Program output could not be read: " + e.getCause().getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while waiting for the program");
        } finally {
            process.destroyForcibly();
        }
    }

    private static void write(Process process, byte[] input) {
        try (OutputStream stream = process.getOutputStream()) {
            stream.write(input);
        } catch (IOException e) {
            // 다 읽기 전에 프로그램이 끝났다. 결과는 종료 코드로 안다
        }
    }

    private static byte[] readAtMost(InputStream stream, int maxBytes) throws IOException {
        byte[] bytes = stream.readNBytes(maxBytes + 1);
        if (bytes.length > maxBytes) {
            throw new IOException("more than " + maxBytes + " bytes");
        }
        return bytes;
    }
}
