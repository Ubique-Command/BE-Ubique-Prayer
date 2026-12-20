package com.ubique.prayer.mypage;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MyProfileControllerTest {
    private final MyProfileRepository repository = mock(MyProfileRepository.class);
    private final MyProfileController controller = new MyProfileController(repository);

    @Test
    void returnsOnlyTheAuthenticatedUsersProfileAndPreventsCaching() {
        var expected = new MyProfile("예시 사용자", "LAY", List.of());
        when(repository.findActiveProfile(42L)).thenReturn(Optional.of(expected));

        var response = controller.getProfile(principal("42"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(new MyProfileController.ProfileResponse(expected));
        assertThat(response.getHeaders().getCacheControl()).contains("no-store", "private");
    }

    @Test
    void rejectsMissingOrInvalidUserIdentityBeforeReadingProfiles() {
        for (Jwt principal : new Jwt[] {null, principal("not-a-user"), principal("0")}) {
            assertThatThrownBy(() -> controller.getProfile(principal))
                    .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                            assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
        }
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsInactiveOrMissingAccounts() {
        when(repository.findActiveProfile(42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> controller.getProfile(principal("42")))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    private static Jwt principal(String subject) {
        return Jwt.withTokenValue("test-principal").header("alg", "HS256").subject(subject).build();
    }
}
