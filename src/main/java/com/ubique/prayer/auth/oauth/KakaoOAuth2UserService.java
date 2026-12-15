package com.ubique.prayer.auth.oauth;

import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

@Service
public class KakaoOAuth2UserService extends DefaultOAuth2UserService {
    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) {
        OAuth2User kakaoUser = super.loadUser(userRequest);
        if (!"kakao".equals(userRequest.getClientRegistration().getRegistrationId())) {
            return kakaoUser;
        }

        KakaoUserInfo userInfo = KakaoUserInfo.from(kakaoUser.getAttributes());
        return new KakaoOAuth2User(kakaoUser, userInfo);
    }
}
