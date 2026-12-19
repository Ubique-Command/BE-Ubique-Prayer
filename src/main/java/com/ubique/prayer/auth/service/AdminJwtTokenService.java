package com.ubique.prayer.auth.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "app.admin.enabled", havingValue = "true")
public class AdminJwtTokenService {
    private static final Logger log = LoggerFactory.getLogger(AdminJwtTokenService.class);
    private static final Duration ACCESS_TOKEN_TTL = Duration.ofMinutes(15);

    private final JwtEncoder jwtEncoder;
    private final String issuer;
    private final String audience;

    public AdminJwtTokenService(
            @Qualifier("adminJwtEncoder") JwtEncoder jwtEncoder,
            @Value("${app.admin.jwt.issuer}") String issuer,
            @Value("${app.admin.jwt.audience}") String audience
    ) {
        this.jwtEncoder = jwtEncoder;
        this.issuer = issuer;
        this.audience = audience;
    }

    public IssuedAdminToken issueAccessToken() {
        log.debug("AdminJwtTokenService.issueAccessToken start");
        try {
            Instant issuedAt = Instant.now();
            Instant expiresAt = issuedAt.plus(ACCESS_TOKEN_TTL);
            String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(
                    JwsHeader.with(MacAlgorithm.HS256).build(),
                    JwtClaimsSet.builder()
                            .issuer(issuer)
                            .subject("admin")
                            .audience(List.of(audience))
                            .issuedAt(issuedAt)
                            .expiresAt(expiresAt)
                            .claim("token_type", "admin_access")
                            .claim("authorities", List.of("ROLE_ADMIN"))
                            .build()
            )).getTokenValue();
            return new IssuedAdminToken(accessToken, ACCESS_TOKEN_TTL.toSeconds());
        } finally {
            log.info("AdminJwtTokenService.issueAccessToken end");
        }
    }

    public record IssuedAdminToken(String accessToken, long expiresIn) { }
}
