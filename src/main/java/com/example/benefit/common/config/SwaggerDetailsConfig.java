package com.example.benefit.common.config;

import com.example.benefit.common.config.SwaggerDescriptions.Api;
import com.example.benefit.common.config.SwaggerDescriptions.Login;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.error.ErrorResponse;
import com.example.benefit.common.error.FieldErrorReason;
import com.fasterxml.jackson.databind.JavaType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.ParameterCustomizer;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;
import org.springframework.util.StringUtils;

/**
 * springdoc이 코드에서 알아내지 못하는 것을 API 문서에 채운다: 설명, 실제 성공 코드, 오류 응답, 자물쇠, 정해진 값의 뜻.
 * 컨트롤러·DTO는 고치지 않고 문서에서만 채우며, 글은 swagger/descriptions.yaml에서 가져온다({@link SwaggerDescriptions}).
 */
@Slf4j
@Configuration
public class SwaggerDetailsConfig {

    private static final String JSON = org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
    private static final String ERROR_SCHEMA = "ErrorResponse";
    /** 필드·파라미터가 어떤 enum인지 적어 두는 임시 표시(클래스 이름). 뜻을 붙인 뒤 지운다. */
    private static final String ENUM_TYPE = "x-enum-type";

    private static final String MEMBER_PATH = "/api/v1/me";
    private static final String OPERATOR_PATH = "/api/v1/admin/";
    /** /me 밖에 있지만 로그인이 필요한 API(SecurityConfig). */
    private static final Set<String> LOGIN_PATHS = Set.of("/api/v1/auth/logout", "/api/v1/auth/reauthenticate");

    private static final Map<String, String> SUCCESS_DESCRIPTIONS = Map.of(
            "200", "성공",
            "201", "등록됨",
            "202", "접수됨. 처리는 이어서 진행된다",
            "204", "성공. 응답 본문이 없다");

    private final SwaggerDescriptions descriptions = SwaggerDescriptions.load();
    private final SwaggerConfig.NestedTypeNameResolver typeNames = new SwaggerConfig.NestedTypeNameResolver();

    @Bean
    public PropertyCustomizer enumFieldMarker() {
        return (property, type) -> {
            Class<?> enumType = property == null ? null : enumTypeOf(type.getType());
            if (enumType != null) {
                property.addExtension(ENUM_TYPE, enumType.getName());
            }
            return property;
        };
    }

    @Bean
    public ParameterCustomizer enumParameterMarker() {
        return (parameter, method) -> {
            Class<?> enumType = parameter == null ? null : enumTypeOf(method.getGenericParameterType());
            if (enumType != null) {
                parameter.addExtension(ENUM_TYPE, enumType.getName());
            }
            return parameter;
        };
    }

    @Bean
    public OpenApiCustomizer apiDetails(ObjectProvider<SpringDocConfigProperties> springDocProperties) {
        boolean openapi31 = springDocProperties.getIfAvailable(SpringDocConfigProperties::new).isOpenapi31();
        return openApi -> {
            addErrorSchemas(openApi, openapi31);
            if (openApi.getPaths() != null) {
                openApi.getPaths().forEach((path, item) -> item.readOperationsMap().forEach(
                        (method, operation) -> describe(path, operation, descriptions.api(method + " " + path))));
            }
            openApi.getComponents().getSchemas().forEach(this::describeFields);
        };
    }

    private static void addErrorSchemas(OpenAPI openApi, boolean openapi31) {
        if (openApi.getComponents() == null) {
            openApi.setComponents(new Components());
        }
        ModelConverters.getInstance(openapi31).readAll(ErrorResponse.class).forEach(openApi.getComponents()::addSchemas);
    }

    private void describe(String path, Operation operation, Api api) {
        if (!StringUtils.hasText(operation.getSummary())) {
            operation.setSummary(api.summary());
        }
        parametersOf(operation).forEach(parameter -> {
            if (!StringUtils.hasText(parameter.getDescription())) {
                parameter.setDescription(descriptions.parameter(api, parameter.getName()));
            }
            parameter.setDescription(withEnumValues(parameter.getDescription(), takeEnumType(parameter.getExtensions())));
        });
        Access access = Access.of(path, api.login());
        operation.setSecurity(access.security());
        operation.setResponses(responses(operation, api, access));
    }

    private static List<Parameter> parametersOf(Operation operation) {
        return operation.getParameters() == null ? List.of() : operation.getParameters();
    }

    private void describeFields(String schemaName, Schema<?> schema) {
        if (schema.getProperties() == null) {
            return;
        }
        schema.getProperties().forEach((name, field) -> {
            if (!StringUtils.hasText(field.getDescription())) {
                field.setDescription(descriptions.field(schemaName, name));
            }
            Class<?> enumType = takeEnumType(field.getExtensions());
            if (field.getItems() != null) {
                takeEnumType(field.getItems().getExtensions());
            }
            field.setDescription(withEnumValues(field.getDescription(), enumType));
        });
    }

    // ---- 응답 ----

    private ApiResponses responses(Operation operation, Api api, Access access) {
        ApiResponses responses = new ApiResponses();
        operation.getResponses().forEach((code, response) -> {
            String actual = api.success() != null && code.equals("200") ? api.success().toString() : code;
            responses.addApiResponse(actual, SUCCESS_DESCRIPTIONS.containsKey(actual) ? success(actual, response, api) : response);
        });
        errorCodes(operation, api, access).forEach((status, codes) ->
                responses.putIfAbsent(status.toString(), errorResponse(codes)));
        return responses;
    }

    private static ApiResponse success(String code, ApiResponse response, Api api) {
        response.setDescription(SUCCESS_DESCRIPTIONS.get(code));
        MediaType body = code.equals("204") || response.getContent() == null ? null : response.getContent().get("*/*");
        if (code.equals("204")) {
            response.setContent(null);
        } else if (body != null) {
            Content content = new Content();
            (api.produces().isEmpty() ? List.of(JSON) : api.produces()).forEach(type -> content.addMediaType(type, body));
            response.setContent(content);
        }
        return response;
    }

    /** 상태 코드 → 그 상태로 주는 오류 코드. 접근 규칙과 받는 값으로 정해지는 것에 설명 파일에 적은 것을 더한다. */
    private static Map<Integer, List<ErrorCode>> errorCodes(Operation operation, Api api, Access access) {
        Set<ErrorCode> codes = new LinkedHashSet<>(access.errors());
        if (operation.getRequestBody() != null || parametersOf(operation).stream().anyMatch(SwaggerDetailsConfig::isTyped)) {
            codes.add(ErrorCode.INVALID_INPUT);
        }
        api.errors().stream().flatMap(SwaggerDetailsConfig::errorCode).forEach(codes::add);
        return codes.stream().collect(Collectors.groupingBy(code -> code.status().value(), TreeMap::new, Collectors.toList()));
    }

    /** 숫자·날짜·정해진 값처럼 형식이 틀리면 400이 되는 파라미터인지. */
    private static boolean isTyped(Parameter parameter) {
        Schema<?> schema = parameter.getSchema();
        if (schema == null) {
            return false;
        }
        boolean text = "string".equals(schema.getType()) || (schema.getTypes() != null && schema.getTypes().contains("string"));
        return !text || schema.getFormat() != null || schema.getEnum() != null;
    }

    /** 설명 파일에 적은 코드가 ErrorCode에서 없어졌어도 문서는 열려야 하므로 건너뛴다. */
    private static Stream<ErrorCode> errorCode(String name) {
        List<ErrorCode> found = Arrays.stream(ErrorCode.values()).filter(code -> code.name().equals(name)).toList();
        if (found.isEmpty()) {
            log.warn("swagger/descriptions.yaml에 적힌 오류 코드가 ErrorCode에 없습니다: {}", name);
        }
        return found.stream();
    }

    private static ApiResponse errorResponse(List<ErrorCode> codes) {
        MediaType body = new MediaType().schema(new Schema<>().$ref(Components.COMPONENTS_SCHEMAS_REF + ERROR_SCHEMA));
        codes.forEach(code -> body.addExamples(code.name(), new Example().summary(code.userMessage()).value(example(code))));
        return new ApiResponse()
                .description(codes.stream()
                        .map(code -> "- `" + code.name() + "` " + code.userMessage())
                        .collect(Collectors.joining("\n")))
                .content(new Content().addMediaType(JSON, body));
    }

    private static ErrorResponse example(ErrorCode code) {
        List<ErrorResponse.FieldError> fieldErrors = code == ErrorCode.INVALID_INPUT
                ? List.of(new ErrorResponse.FieldError("입력값 이름", FieldErrorReason.REQUIRED, "필수 입력값이에요"))
                : List.of();
        return ErrorResponse.of(code, code.userMessage(), fieldErrors, "a1b2c3d4e5f6");
    }

    // ---- 정해진 값(enum) ----

    /** 필드·파라미터가 enum이거나 enum의 목록, enum을 키로 쓰는 표이면 그 enum. 아니면 null. */
    private static Class<?> enumTypeOf(Type type) {
        JavaType javaType = Json.mapper().constructType(type);
        if (javaType.isMapLikeType()) {
            javaType = javaType.getKeyType();
        } else if (javaType.isCollectionLikeType()) {
            javaType = javaType.getContentType();
        }
        return javaType.isEnumType() ? javaType.getRawClass() : null;
    }

    /** 임시 표시를 떼어 enum을 돌려준다. 표시가 없으면 null. */
    private static Class<?> takeEnumType(Map<String, Object> extensions) {
        Object enumType = extensions == null ? null : extensions.remove(ENUM_TYPE);
        return enumType == null ? null : ClassUtils.resolveClassName(enumType.toString(), null);
    }

    /** 설명 뒤에 값마다 뜻을 붙인다. 뜻을 모르거나 설명에 이미 값이 다 적혀 있으면 그대로 둔다. */
    private String withEnumValues(String description, Class<?> enumType) {
        if (enumType == null) {
            return description;
        }
        List<Enum<?>> values = Arrays.stream(enumType.getEnumConstants()).<Enum<?>>map(value -> (Enum<?>) value).toList();
        boolean written = description != null && values.stream().allMatch(value -> description.contains(value.name()));
        if (written || values.stream().allMatch(value -> meaningOf(enumType, value) == null)) {
            return description;
        }
        String meanings = values.stream()
                .map(value -> {
                    String meaning = meaningOf(enumType, value);
                    return "- `" + value.name() + "`" + (meaning == null ? "" : " " + meaning);
                })
                .collect(Collectors.joining("\n"));
        return description == null ? meanings : description + "\n\n" + meanings;
    }

    private String meaningOf(Class<?> enumType, Enum<?> value) {
        String written = descriptions.enumValue(typeNames.getNameOfClass(enumType), value.name());
        if (written != null) {
            return written;
        }
        Method label = Stream.of("label", "getLabel")
                .map(name -> ReflectionUtils.findMethod(enumType, name))
                .filter(method -> method != null && method.getReturnType() == String.class)
                .findFirst().orElse(null);
        if (label == null) {
            return null;
        }
        ReflectionUtils.makeAccessible(label);
        return (String) ReflectionUtils.invokeMethod(label, value);
    }

    // ---- 자물쇠 ----

    /** 누가 부를 수 있는지. SecurityConfig의 접근 규칙과 같게 둔다. */
    private enum Access {
        PUBLIC, LOGIN_OPTIONAL, MEMBER, OPERATOR;

        static Access of(String path, Login login) {
            if (path.startsWith(OPERATOR_PATH)) {
                return OPERATOR;
            }
            if (path.equals(MEMBER_PATH) || path.startsWith(MEMBER_PATH + "/") || LOGIN_PATHS.contains(path)) {
                return MEMBER;
            }
            return login == Login.optional ? LOGIN_OPTIONAL : PUBLIC;
        }

        /** 이 중 하나로 부른다. 빈 항목은 로그인하지 않아도 된다는 뜻이고, null이면 자물쇠가 없다. */
        List<SecurityRequirement> security() {
            SecurityRequirement token = new SecurityRequirement().addList(SwaggerConfig.BEARER_AUTH);
            SecurityRequirement devMemberId = new SecurityRequirement().addList(SwaggerConfig.DEV_MEMBER_ID);
            return switch (this) {
                case PUBLIC -> null;
                case LOGIN_OPTIONAL -> List.of(new SecurityRequirement(), token, devMemberId);
                case MEMBER -> List.of(token, devMemberId);
                case OPERATOR -> List.of(token);
            };
        }

        List<ErrorCode> errors() {
            return switch (this) {
                case PUBLIC, LOGIN_OPTIONAL -> List.of();
                case MEMBER -> List.of(ErrorCode.UNAUTHORIZED, ErrorCode.TOKEN_EXPIRED);
                case OPERATOR -> List.of(ErrorCode.UNAUTHORIZED, ErrorCode.TOKEN_EXPIRED, ErrorCode.FORBIDDEN);
            };
        }
    }
}
