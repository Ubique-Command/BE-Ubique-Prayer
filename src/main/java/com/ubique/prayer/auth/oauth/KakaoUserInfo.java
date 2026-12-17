package com.ubique.prayer.auth.oauth;

import java.util.Map;

/** Kakao profile values retained for the pending signup flow. */
public record KakaoUserInfo(
        String providerUserId,
        String name,
        String phoneNumber,
        String email,
        String birthYear,
        String birthday
) {
    public static KakaoUserInfo from(Map<String, Object> attributes) {
        Object rawId = attributes.get("id");
        if (rawId == null) {
            throw new IllegalArgumentException("Kakao user response is missing id");
        }
        Map<?, ?> account = asMap(attributes.get("kakao_account"));
        return new KakaoUserInfo(
                String.valueOf(rawId),
                stringValue(account.get("name")),
                stringValue(account.get("phone_number")),
                stringValue(account.get("email")),
                stringValue(account.get("birthyear")),
                stringValue(account.get("birthday"))
        );
    }

    private static Map<?, ?> asMap(Object value) {
        return value instanceof Map<?, ?> map ? map : Map.of();
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
