package com.ubique.prayer.auth.oauth;

import java.util.Collection;
import java.util.Map;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.user.OAuth2User;

/** OAuth2 principal that keeps Kakao's original attributes and normalized profile. */
public final class KakaoOAuth2User implements OAuth2User {
    private final OAuth2User delegate;
    private final KakaoUserInfo userInfo;

    public KakaoOAuth2User(OAuth2User delegate, KakaoUserInfo userInfo) {
        this.delegate = delegate;
        this.userInfo = userInfo;
    }

    public KakaoUserInfo userInfo() {
        return userInfo;
    }

    @Override
    public Map<String, Object> getAttributes() {
        return delegate.getAttributes();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return delegate.getAuthorities();
    }

    @Override
    public String getName() {
        return userInfo.providerUserId();
    }
}
