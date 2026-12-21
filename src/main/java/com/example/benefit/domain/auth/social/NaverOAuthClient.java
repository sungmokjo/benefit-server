package com.example.benefit.domain.auth.social;

import com.example.benefit.domain.auth.config.AuthProperties;
import com.example.benefit.domain.member.entity.SocialProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.Map;

@Component
public class NaverOAuthClient extends AbstractSocialOAuthClient {

    private static final String TOKEN_URI = "https://nid.naver.com/oauth2.0/token";
    private static final String USER_URI = "https://openapi.naver.com/v1/nid/me";

    private final AuthProperties properties;

    public NaverOAuthClient(AuthProperties properties) {
        this.properties = properties;
    }

    @Override
    public SocialProvider provider() {
        return SocialProvider.NAVER;
    }

    @Override
    public SocialUserInfo fetchUser(String authorizationCode, String redirectUri, String state) {
        AuthProperties.Client client = requireConfigured(properties.social().naver());

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", client.clientId());
        form.add("client_secret", client.clientSecret());
        form.add("code", authorizationCode);
        if (state != null) {
            form.add("state", state);
        }

        Map<String, Object> token = call(() -> restClient.post()
                .uri(TOKEN_URI)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JSON_MAP));
        String accessToken = requireText(token.get("access_token"));

        Map<String, Object> body = call(() -> restClient.get()
                .uri(USER_URI)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .body(JSON_MAP));
        Map<String, Object> user = asMap(body.get("response"));

        String id = requireText(user.get("id"));
        String email = (String) user.get("email");
        String name = user.get("name") != null ? (String) user.get("name") : (String) user.get("nickname");
        return new SocialUserInfo(SocialProvider.NAVER, id, email, name);
    }
}
