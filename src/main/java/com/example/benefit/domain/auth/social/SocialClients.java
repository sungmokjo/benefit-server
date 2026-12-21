package com.example.benefit.domain.auth.social;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.member.entity.SocialProvider;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class SocialClients {

    private final Map<SocialProvider, SocialOAuthClient> clients = new EnumMap<>(SocialProvider.class);

    public SocialClients(List<SocialOAuthClient> clientList) {
        clientList.forEach(client -> clients.put(client.provider(), client));
    }

    public SocialUserInfo fetchUser(SocialProvider provider, String authorizationCode, String redirectUri, String state) {
        SocialOAuthClient client = clients.get(provider);
        if (client == null) {
            throw new ApiException(ErrorCode.INVALID_INPUT, "지원하지 않는 소셜 로그인이에요");
        }
        return client.fetchUser(authorizationCode, redirectUri, state);
    }
}
