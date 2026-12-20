package com.ubique.prayer.config;

import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.admin.enabled", havingValue = "true")
public class AdminJwtConfig {

    @Bean(name="adminJwtSecretKey")
    SecretKey adminJwtSecretKey(@Value("${app.admin.jwt.secret}") String encodedSecret) {
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(encodedSecret);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("JWT_SECRET must be a Base64-encoded secret", exception);
        }
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes");
        }
        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    @Bean(name="adminJwtEncoder")
    JwtEncoder adminJwtEncoder(SecretKey adminJwtSecretKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(adminJwtSecretKey));
    }

    @Bean(name="adminJwtDecoder")
    JwtDecoder adminJwtDecoder(
            SecretKey adminJwtSecretKey,
            @Value("${app.admin.jwt.issuer}") String issuer
    ) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(adminJwtSecretKey)
                                                   .macAlgorithm(MacAlgorithm.HS256)
                                                   .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }
}
