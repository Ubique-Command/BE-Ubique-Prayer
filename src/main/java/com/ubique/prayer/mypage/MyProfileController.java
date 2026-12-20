package com.ubique.prayer.mypage;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/users/me")
public class MyProfileController {
    private final MyProfileRepository profiles;

    MyProfileController(MyProfileRepository profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public ResponseEntity<ProfileResponse> getProfile(@AuthenticationPrincipal Jwt jwt) {
        long userId = authenticatedUserId(jwt);
        MyProfile profile = profiles.findActiveProfile(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(new ProfileResponse(profile));
    }

    private static long authenticatedUserId(Jwt jwt) {
        if (jwt != null) {
            try {
                long userId = Long.parseLong(jwt.getSubject());
                if (userId > 0) {
                    return userId;
                }
            } catch (NumberFormatException ignored) {
                // A validated token still needs a valid service user identifier.
            }
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }

    public record ProfileResponse(MyProfile data) { }
}
