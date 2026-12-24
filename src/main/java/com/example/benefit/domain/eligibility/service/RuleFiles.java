package com.example.benefit.domain.eligibility.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

/** 서버에 들어 있는 규칙 파일을 모두 읽는다. 잘못된 파일은 그 파일만 건너뛴다(CI가 먼저 막으므로 보통은 없다). */
@Slf4j
@Component
@RequiredArgsConstructor
class RuleFiles {

    static final String LOCATION = "classpath*:rules/**/*.json";

    private final RuleFileReader reader;

    /** @throws IOException 규칙 폴더를 읽지 못했을 때. 이때는 규칙을 하나도 바꾸지 않아야 한다 */
    Loaded load() throws IOException {
        List<Resource> resources = Arrays.stream(new PathMatchingResourcePatternResolver().getResources(LOCATION))
                .sorted(Comparator.comparing(Resource::getFilename))
                .toList();
        List<RuleFile> files = new ArrayList<>();
        List<String> broken = new ArrayList<>();
        for (Resource resource : resources) {
            try {
                files.addAll(reader.read(resource.getFilename(), resource.getContentAsString(StandardCharsets.UTF_8)));
            } catch (RuleFileException e) {
                log.error("[ops-alert] 규칙 파일을 건너뛰었어요: {}", e.getMessage());
                broken.add(resource.getFilename());
            }
        }
        return new Loaded(List.copyOf(files), List.copyOf(broken));
    }

    /** @param broken 형식이 잘못돼 건너뛴 파일 이름 */
    record Loaded(List<RuleFile> files, List<String> broken) {
    }
}
