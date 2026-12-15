package com.ubique.prayer.config;

import java.io.IOException;
import java.security.interfaces.RSAPublicKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;

/** Verifies already-issued service tokens; does not implement social login or token issuance. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "prayer.auth.enabled", havingValue = "true")
public class ServiceJwtConfig {
    @Bean
    public JwtDecoder serviceJwtDecoder(@Value("${prayer.auth.public-key-location}") Resource publicKey,
        @Value("${prayer.auth.issuer}") String issuer,
        @Value("${prayer.auth.audience}") String audience) throws IOException {
        if(issuer.isBlank() || audience.isBlank()) throw new IllegalArgumentException("JWT issuer/audience must not be blank");
        RSAPublicKey key;
        try(var stream=publicKey.getInputStream()) { key=RsaKeyConverters.x509().convert(stream); }
        NimbusJwtDecoder decoder=NimbusJwtDecoder.withPublicKey(key).build();
        OAuth2TokenValidator<Jwt> claims=jwt -> {
            boolean valid=jwt.getExpiresAt()!=null && jwt.getAudience()!=null && jwt.getAudience().contains(audience);
            try { valid=valid && Long.parseLong(jwt.getSubject())>0; }
            catch(RuntimeException e) { valid=false; }
            return valid?OAuth2TokenValidatorResult.success():OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token","Invalid service token claims",null));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),claims));
        return decoder;
    }
}
