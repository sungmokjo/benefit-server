package com.example.benefit.common.config;

import com.example.benefit.common.security.CurrentMemberId;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.core.jackson.TypeNameResolver;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.core.util.Json31;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.ArrayList;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * API 문서. Swagger UI는 /swagger-ui/index.html, OpenAPI JSON은 /v3/api-docs (감추려면 SWAGGER_ENABLED=false).
 * API·필드 설명은 컨트롤러·DTO의 javadoc에서 가져온다(therapi-runtime-javadoc).
 */
@Configuration
public class SwaggerConfig {

    static final String BEARER_AUTH = "bearerAuth";
    static final String DEV_MEMBER_ID = "devMemberId";

    /**
     * {@code @Tag}를 달지 않은 컨트롤러의 기능 묶음(태그) 이름. springdoc은 클래스 이름으로 'favorite-controller' 같은
     * 영어 이름을 붙이므로, 컨트롤러 코드는 그대로 두고 문서에서만 한국어 이름으로 바꾼다(설명은 컨트롤러 javadoc 그대로).
     * 컨트롤러에 {@code @Tag}를 달면 그 이름이 쓰이고 여기 줄은 쓰이지 않는다. 새 컨트롤러는 여기에 한 줄 더하면 된다.
     */
    static final Map<String, String> KOREAN_TAG_NAMES = Map.ofEntries(
            Map.entry("auth-controller", "로그인·인증"),
            Map.entry("account-controller", "계정"),
            Map.entry("member-controller", "회원 탈퇴"),
            Map.entry("onboarding-controller", "상황 입력"),
            Map.entry("follow-up-controller", "보완 질문"),
            Map.entry("profile-controller", "내 정보"),
            Map.entry("privacy-access-controller", "개인정보 열람·삭제"),
            Map.entry("privacy-export-controller", "개인정보 내보내기"),
            Map.entry("privacy-suspension-controller", "개인정보 처리 정지"),
            Map.entry("home-controller", "홈"),
            Map.entry("benefit-controller", "맞춤 혜택"),
            Map.entry("missed-benefit-controller", "놓친 혜택"),
            Map.entry("policy-controller", "정책 조회"),
            Map.entry("policy-filter-controller", "정책 필터 코드"),
            Map.entry("region-code-controller", "지역 코드"),
            Map.entry("favorite-controller", "관심 정책"),
            Map.entry("schedule-controller", "신청 일정"),
            Map.entry("application-controller", "신청 이력"),
            Map.entry("received-benefit-controller", "수령 혜택"),
            Map.entry("dashboard-controller", "마이페이지 요약"),
            Map.entry("notification-controller", "알림"),
            Map.entry("notice-controller", "공지사항"),
            Map.entry("banner-controller", "배너"),
            Map.entry("faq-controller", "자주 묻는 질문"),
            Map.entry("inquiry-controller", "1:1 문의"),
            Map.entry("legal-document-controller", "약관·정책 문서"),
            Map.entry("admin-inquiry-controller", "운영자 - 1:1 문의"),
            Map.entry("admin-legal-document-controller", "운영자 - 약관·정책 문서"),
            Map.entry("admin-privacy-suspension-controller", "운영자 - 개인정보 처리 정지"));

    static {
        // 로그인한 회원 ID는 토큰(개발 중에는 X-Member-Id 헤더)으로 넣으므로 요청 파라미터로 보이지 않게 한다.
        SpringDocUtils.getConfig().addAnnotationsToIgnore(CurrentMemberId.class);
    }

    @Bean
    public OpenAPI benefitOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("혜택바로 API")
                        .version("v1")
                        .description("""
                                - 성공 응답은 `data`(목록이면 `meta`도)에 담는다.
                                - 실패 응답은 `error.code`·`error.message`(입력값 오류면 `error.fieldErrors`도)와 `traceId`를 준다.
                                - 회원 API(`/api/v1/me/**`)는 Authorize에 로그인 응답의 `accessToken`을 넣고 부른다. \
                                운영자 API(`/api/v1/admin/**`)는 운영자 권한이 있는 토큰이 있어야 한다.
                                - 서버를 `AUTH_DEV_HEADER_ENABLED=true`로 띄웠다면 회원 API는 `X-Member-Id`에 회원 ID만 넣어도 된다."""))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("로그인 응답의 accessToken"))
                        .addSecuritySchemes(DEV_MEMBER_ID, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-Member-Id")
                                .description("개발용 회원 ID. 서버를 AUTH_DEV_HEADER_ENABLED=true로 띄웠을 때만, 회원 API에만 된다")))
                // 둘 중 하나로 로그인한다
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH))
                .addSecurityItem(new SecurityRequirement().addList(DEV_MEMBER_ID));
    }

    /** 영어 기본 태그 이름을 {@link #KOREAN_TAG_NAMES}의 한국어 이름으로 바꾼다(API별 태그와 태그 목록 둘 다). */
    @Bean
    public OpenApiCustomizer koreanTagNames() {
        return openApi -> {
            if (openApi.getPaths() != null) {
                openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> {
                    if (operation.getTags() != null) {
                        operation.setTags(new ArrayList<>(operation.getTags().stream().map(SwaggerConfig::koreanTagName).toList()));
                    }
                }));
            }
            if (openApi.getTags() != null) {
                openApi.getTags().forEach(tag -> tag.setName(koreanTagName(tag.getName())));
            }
        };
    }

    private static String koreanTagName(String name) {
        return KOREAN_TAG_NAMES.getOrDefault(name, name);
    }

    /**
     * 요청·응답 모양(schema) 이름. 기본은 클래스 이름만 써서 여러 DTO 안의 Item·Row 같은 record가 하나로 덮이므로
     * 안쪽 클래스는 바깥 클래스 이름을 붙인다(예: ComparisonResponse.Value).
     * springdoc 기본 ModelResolver를 이것으로 바꾼다. 설정은 기본과 같게 두고(OpenAPI 3.1이면 Json31), 가장 먼저 등록해
     * javadoc 설명 등을 붙이는 springdoc 변환기들이 이 앞에서 감싸게 한다.
     */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public ModelResolver modelResolver(ObjectProvider<SpringDocConfigProperties> springDocProperties) {
        boolean openapi31 = springDocProperties.getIfAvailable(SpringDocConfigProperties::new).isOpenapi31();
        return new ModelResolver(openapi31 ? Json31.mapper() : Json.mapper(), new NestedTypeNameResolver()).openapi31(openapi31);
    }

    static final class NestedTypeNameResolver extends TypeNameResolver {

        @Override
        protected String getNameOfClass(Class<?> cls) {
            Class<?> enclosing = cls.getEnclosingClass();
            return enclosing == null ? super.getNameOfClass(cls) : getNameOfClass(enclosing) + "." + cls.getSimpleName();
        }
    }
}
