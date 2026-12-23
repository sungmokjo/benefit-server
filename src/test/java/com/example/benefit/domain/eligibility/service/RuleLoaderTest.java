package com.example.benefit.domain.eligibility.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.benefit.domain.eligibility.service.RuleFiles.Loaded;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RuleLoaderTest {

    private static final Loaded NO_FILES = new Loaded(List.of(), List.of());

    private final RuleFiles files = mock(RuleFiles.class);
    private final RuleSyncService syncService = mock(RuleSyncService.class);
    private final RuleRejudger rejudger = mock(RuleRejudger.class);
    private final RuleLoader loader = new RuleLoader(files, syncService, rejudger);

    @Test
    void 규칙이_바뀐_정책만_다시_판정하고_바뀐_것이_없으면_판정하지_않는다() throws IOException {
        given(files.load()).willReturn(NO_FILES);
        given(syncService.sync(NO_FILES)).willReturn(Set.of(), Set.of(7L));

        loader.load();
        verify(rejudger, never()).rejudgeAsync(any());

        loader.load();
        verify(rejudger).rejudgeAsync(Set.of(7L));
    }

    @Test
    void 반영하지_못해도_서버_시작이나_수집을_막지_않는다() throws IOException {
        given(files.load()).willThrow(new IOException("읽을 수 없음")).willReturn(NO_FILES);
        given(syncService.sync(NO_FILES)).willThrow(new IllegalStateException("DB 오류"));

        assertThatCode(loader::load).doesNotThrowAnyException();
        assertThatCode(loader::load).doesNotThrowAnyException();
        verify(rejudger, never()).rejudgeAsync(any());
    }
}
