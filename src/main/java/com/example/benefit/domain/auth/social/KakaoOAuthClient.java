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
public class KakaoOAuthClient extends AbstractSocialOAuthClient {

    private static final String TOKEN_URI = "https://kauth.kakao.com/oauth/token";
    private static final String USER_URI = "https://kapi.kakao.com/v2/user/me";

    private final AuthProperties properties;

    public KakaoOAuthClient(AuthProperties properties) {
        this.properties = properties;
    }

    @Override
    public SocialProvider provider() {
        return SocialProvider.KAKAO;
    }

    @Override
    public SocialUserInfo fetchUser(String authorizationCode, String redirectUri, String state) {
        AuthProperties.Client client = requireConfigured(properties.social().kakao());

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", client.clientId());
        form.add("redirect_uri", redirectUri);
        form.add("code", authorizationCode);
        if (client.clientSecret() != null && !client.clientSecret().isBlank()) {
            form.add("client_secret", client.clientSecret());
        }

        Map<String, Object> token = call(() -> restClient.post()
                .uri(TOKEN_URI)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JSON_MAP));
        String accessToken = requireText(token.get("access_token"));

        Map<String, Object> user = call(() -> restClient.get()
                .uri(USER_URI)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .body(JSON_MAP));

        String id = requireText(user.get("id"));
        Map<String, Object> account = asMap(user.get("kakao_account"));
        String email = null;
        if (Boolean.TRUE.equals(account.get("is_email_valid")) && Boolean.TRUE.equals(account.get("is_email_verified"))) {
            email = (String) account.get("email");
        }
        String name = (String) asMap(account.get("profile")).get("nickname");
        return new SocialUserInfo(SocialProvider.KAKAO, id, email, name);
    }
}
