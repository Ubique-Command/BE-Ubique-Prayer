package com.ubique.prayer.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import org.springframework.http.ResponseCookie;
import java.util.UUID;

import com.ubique.prayer.auth.domain.RefreshToken;
import com.ubique.prayer.auth.domain.Role;
import com.ubique.prayer.auth.domain.UserAccount;
import com.ubique.prayer.auth.repository.RefreshTokenRepository;
import com.ubique.prayer.auth.repository.RoleRepository;
import com.ubique.prayer.auth.repository.UserAccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class JwtTokenService {
    private static final Duration ACCESS_TOKEN_TTL = Duration.ofMinutes(15);
    private static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(14);

    private final JwtEncoder jwtEncoder;
    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final SecureRandom secureRandom = new SecureRandom();
    private final String issuer;
    private final boolean secureCookie;

    public JwtTokenService(
            JwtEncoder jwtEncoder,
            UserAccountRepository userAccountRepository,
            RoleRepository roleRepository,
            RefreshTokenRepository refreshTokenRepository,
            @Value("${app.jwt.issuer}") String issuer,
            @Value("${app.cookie.secure:true}") boolean secureCookie
    ) {
        this.jwtEncoder = jwtEncoder;
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.issuer = issuer;
        this.secureCookie = secureCookie;
    }

    // JWT token 발급
    @Transactional
    public IssuedTokens issueForUser(Long userId) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("회원정보 없음 - 계정 없음"));
        Role role = roleRepository.findById(user.getBaseRoleId())
                .orElseThrow(() -> new IllegalStateException("회원정보 없음 - 역할 없음"));
        return issueFor(user, role, UUID.randomUUID());
    }

    // JWT token 갱신
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public IssuedTokens rotateRefreshToken(String rawRefreshToken) {
        String tokenHash = sha256(rawRefreshToken);
        RefreshToken storedToken = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is invalid"));
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        if (storedToken.getRevokedAt() != null) {
            refreshTokenRepository.revokeFamily(storedToken.getTokenFamilyId());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token reuse detected");
        }
        if (!storedToken.getExpiresAt().isAfter(now)) {
            storedToken.revoke(now);
            refreshTokenRepository.save(storedToken);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token has expired");
        }

        storedToken.revoke(now);
        refreshTokenRepository.save(storedToken);
        UserAccount user = userAccountRepository.findById(storedToken.getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User account not found"));
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User account is inactive");
        }
        Role role = roleRepository.findById(user.getBaseRoleId())
                .orElseThrow(() -> new IllegalStateException("User base role not found"));
        return issueFor(user, role, storedToken.getTokenFamilyId());
    }

    private IssuedTokens issueFor(UserAccount user, Role role, UUID tokenFamilyId) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(ACCESS_TOKEN_TTL);
        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer(issuer)
                        .subject(user.getUserId().toString())
                        .issuedAt(issuedAt)
                        .expiresAt(expiresAt)
                        .claim("name", user.getName())
                        .claim("authorities", List.of("ROLE_" + role.getCode()))
                        .build()
        )).getTokenValue();

        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        OffsetDateTime refreshExpiresAt = OffsetDateTime.now(ZoneOffset.UTC).plus(REFRESH_TOKEN_TTL);
        refreshTokenRepository.save(new RefreshToken(
                user.getUserId(), sha256(refreshToken), tokenFamilyId, refreshExpiresAt
        ));
        return new IssuedTokens(accessToken, refreshToken, user.getUserId(), user.getName(), role.getCode(), ACCESS_TOKEN_TTL.toSeconds());
    }

    public String refreshCookie(String rawToken) {
        return ResponseCookie.from("ubique_refresh", rawToken)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(REFRESH_TOKEN_TTL)
                .build().toString();
    }

    private String sha256(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    public record IssuedTokens(String accessToken, String refreshToken, Long userId, String name, String role, long expiresIn) { }
}
