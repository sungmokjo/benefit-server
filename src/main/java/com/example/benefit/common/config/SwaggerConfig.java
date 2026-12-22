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
