package com.ubique.prayer.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HexFormat;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import com.ubique.prayer.auth.oauth.KakaoUserInfo;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Keeps a newly authenticated Kakao profile temporarily until signup is completed. */
@Service
public class PendingSignupTicketService {
    private static final String KEY_PREFIX = "auth:signup-ticket:";
    private static final Duration TICKET_TTL = Duration.ofMinutes(5);
    private static final int TOKEN_BYTES = 32;

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;
    private final SecureRandom secureRandom = new SecureRandom();

    public PendingSignupTicketService(StringRedisTemplate redisTemplate, JsonMapper jsonMapper) {
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper;
    }

    /** Stores the profile under a hash of a cryptographically random bearer ticket. */
    public String create(KakaoUserInfo userInfo) {
        byte[] randomBytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(randomBytes);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        PendingSignupProfile profile = new PendingSignupProfile(
                userInfo.providerUserId(),
                userInfo.name(),
                normalizeKoreanPhone(userInfo.phoneNumber()),
                userInfo.email(),
                userInfo.birthYear(),
                userInfo.birthday()
        );

        try {
            redisTemplate.opsForValue().set(keyFor(ticket), jsonMapper.writeValueAsString(profile), TICKET_TTL);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize pending signup profile", exception);
        }
        return ticket;
    }

    /** Returns the profile while leaving the ticket valid for the signup form session. */
    public PendingSignupProfile getProfile(String ticket) {
        String serialized = redisTemplate.opsForValue().get(keyFor(ticket));
        if (serialized == null) {
            throw new ResponseStatusException(HttpStatus.GONE, "Signup ticket is invalid or expired");
        }
        try {
            return jsonMapper.readValue(serialized, PendingSignupProfile.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not read pending signup profile", exception);
        }
    }

    public void delete(String ticket) {
        redisTemplate.delete(keyFor(ticket));
    }

    private String keyFor(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Signup ticket is required");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(ticket.getBytes(StandardCharsets.UTF_8));
            return KEY_PREFIX + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private String normalizeKoreanPhone(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isBlank()) return null;
        String digits = phoneNumber.replaceAll("\\D", "");
        if (digits.startsWith("82")) return "0" + digits.substring(2);
        return digits;
    }

    public record PendingSignupProfile(
            String providerUserId,
            String name,
            String phoneNumber,
            String email,
            String birthYear,
            String birthday
    ) {
        public LocalDate birthDate() {
            if (birthYear == null || birthday == null
                    || !birthYear.matches("\\d{4}") || !birthday.matches("\\d{4}")) {
                return null;
            }
            try {
                return LocalDate.of(
                        Integer.parseInt(birthYear),
                        Integer.parseInt(birthday.substring(0, 2)),
                        Integer.parseInt(birthday.substring(2, 4))
                );
            } catch (DateTimeException | NumberFormatException exception) {
                return null;
            }
        }
    }
}
