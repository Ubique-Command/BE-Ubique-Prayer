package com.ubique.prayer.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@ConditionalOnProperty(name = "app.admin.enabled", havingValue = "true")
public class AdminService {
    private static final Logger log = LoggerFactory.getLogger(AdminService.class);

    private final String configuredUsername;
    private final String configuredPassword;
    private final AdminJwtTokenService adminJwtTokenService;

    public AdminService(
            @Value("${app.admin.username:}") String configuredUsername,
            @Value("${app.admin.password:}") String configuredPassword,
            AdminJwtTokenService adminJwtTokenService
    ) {
        this.configuredUsername = configuredUsername;
        this.configuredPassword = configuredPassword;
        this.adminJwtTokenService = adminJwtTokenService;
    }

    // 관리자용 로그인 서비스
    public AdminJwtTokenService.IssuedAdminToken login(String username, String password) {
        log.debug("Admin login attempt received");
        if (configuredUsername.isBlank() || configuredPassword.isBlank()) {
            log.error("Admin login unavailable: username or password is not configured");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "관리자 로그인이 설정되지 않았습니다.");
        }
        if (!matches(configuredUsername, username) || !matches(configuredPassword, password)) {
            log.warn("Admin login rejected: invalid credentials");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "아이디 또는 비밀번호가 올바르지 않습니다.");
        }
        log.info("Admin login succeeded");
        return adminJwtTokenService.issueAccessToken();
    }

    private boolean matches(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8)
        );
    }
}
