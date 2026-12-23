package com.example.benefit.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.benefit.support.ApiTestSupport;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class SecurityConfigTest extends ApiTestSupport {

    private static final Authentication NOT_LOGGED_IN = new AnonymousAuthenticationToken("test", "anonymousUser",
            AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired
    private SecurityFilterChain filterChain;

    @Test
    void 공개_목록에_있는_API만_로그인_없이_부를_수_있다() {
        List<Api> listed = allApis().filter(SecurityConfigTest::isListedAsPublic).toList();

        assertThat(allApis().filter(this::isOpenToAnyone)).isNotEmpty().containsExactlyInAnyOrderElementsOf(listed);
    }

    @Test
    void 공개_목록에_적은_주소는_모두_실제로_있는_API다() {
        List<Api> apis = allApis().toList();

        assertThat(SecurityConfig.PUBLIC_GET_APIS).allMatch(pattern -> apis.stream().anyMatch(api -> api.matches("GET", pattern)));
        assertThat(SecurityConfig.PUBLIC_POST_APIS).allMatch(pattern -> apis.stream().anyMatch(api -> api.matches("POST", pattern)));
    }

    @Test
    void 공개_목록에_없는_주소는_없는_주소라도_로그인부터_해야_한다() throws Exception {
        mockMvc.perform(get("/api/v1/not-listed"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/v1/not-listed").with(member(1L)))
                .andExpect(status().isNotFound());
    }

    /** 링크 미리보기나 접속 확인 도구는 내용 없이 HEAD로 묻는다. 스프링은 GET API에 HEAD도 받아 준다. */
    @Test
    void 공개_조회_API는_HEAD로도_열리고_나머지는_막힌다() throws Exception {
        mockMvc.perform(head("/api/v1/terms")).andExpect(status().isOk());
        mockMvc.perform(head("/api/v1/me/account")).andExpect(status().isUnauthorized());
        mockMvc.perform(head("/api/v1/admin/notices")).andExpect(status().isUnauthorized());
    }

    @Test
    void API_문서와_헬스체크는_로그인_없이_열린다() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    /** API를 부르지 않고 SecurityConfig의 접근 규칙만 본다. */
    private boolean isOpenToAnyone(Api api) {
        AuthorizationFilter rules = filterChain.getFilters().stream()
                .filter(AuthorizationFilter.class::isInstance).map(AuthorizationFilter.class::cast).findFirst().orElseThrow();
        return rules.getAuthorizationManager()
                .authorize(() -> NOT_LOGGED_IN, new MockHttpServletRequest(api.method(), api.samplePath())).isGranted();
    }

    /** 컨트롤러에 있는 모든 API. */
    private Stream<Api> allApis() {
        return handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream()
                        .filter(path -> path.startsWith("/api/"))
                        .flatMap(path -> mapping.getMethodsCondition().getMethods().stream()
                                .map(method -> new Api(method.name(), path))));
    }

    private static boolean isListedAsPublic(Api api) {
        return Stream.of(SecurityConfig.PUBLIC_GET_APIS).anyMatch(pattern -> api.matches("GET", pattern))
                || Stream.of(SecurityConfig.PUBLIC_POST_APIS).anyMatch(pattern -> api.matches("POST", pattern));
    }

    private record Api(String method, String path) {

        /** 주소의 {policyId} 같은 자리를 아무 값으로 채운다. */
        String samplePath() {
            return path.replaceAll("\\{[^}]+}", "1");
        }

        boolean matches(String method, String pattern) {
            return this.method.equals(method) && new AntPathMatcher().match(pattern, samplePath());
        }
    }
}
