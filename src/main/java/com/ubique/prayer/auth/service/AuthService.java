package com.ubique.prayer.auth.service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.ubique.prayer.auth.domain.Role;
import com.ubique.prayer.auth.domain.SocialAccount;
import com.ubique.prayer.auth.domain.UnitMembership;
import com.ubique.prayer.auth.domain.UserAccount;
import com.ubique.prayer.auth.oauth.KakaoUserInfo;
import com.ubique.prayer.auth.repository.RoleRepository;
import com.ubique.prayer.auth.repository.SocialAccountRepository;
import com.ubique.prayer.auth.repository.UnitMembershipRepository;
import com.ubique.prayer.auth.repository.UserAccountRepository;
import com.ubique.prayer.auth.dto.SignupRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.ubique.prayer.communityunit.domain.CommunityUnit;
import com.ubique.prayer.communityunit.domain.UnitStatus;
import com.ubique.prayer.communityunit.domain.UnitType;
import com.ubique.prayer.communityunit.repository.CommunityUnitRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private final SocialAccountRepository socialAccountRepository;
    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final UnitMembershipRepository unitMembershipRepository;
    private final CommunityUnitRepository communityUnitRepository;
    private final PendingSignupTicketService pendingSignupTicketService;

    public AuthService(
            SocialAccountRepository socialAccountRepository,
            UserAccountRepository userAccountRepository,
            RoleRepository roleRepository,
            UnitMembershipRepository unitMembershipRepository,
            CommunityUnitRepository communityUnitRepository,
            PendingSignupTicketService pendingSignupTicketService
    ) {
        this.socialAccountRepository = socialAccountRepository;
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.unitMembershipRepository = unitMembershipRepository;
        this.communityUnitRepository = communityUnitRepository;
        this.pendingSignupTicketService = pendingSignupTicketService;
    }

    @Transactional
    public KakaoLoginDecision processKakaoLogin(KakaoUserInfo kakaoUser) {
        log.debug("AuthService.processKakaoLogin start");
        try {
        // 카카오가 발급한 고유 회원 ID로 연결 계정을 찾기
        SocialAccount socialAccount = socialAccountRepository
                .findByProviderAndProviderUserId("KAKAO", kakaoUser.providerUserId())
                .orElse(null);

        // 연결된 계정이 없으면 
        if (socialAccount == null) {
            // 회원가입 요청
            String signupTicket = pendingSignupTicketService.create(kakaoUser);
            return KakaoLoginDecision.signupRequired(kakaoUser, signupTicket);
        }

        // 연결된 소셜 계정의  고유 회원 ID로 우리 서비스 회원을 조회합니다.
        UserAccount user = userAccountRepository.findById(socialAccount.getUserId())
                .orElseThrow(() -> {
                    log.error("AuthService.processKakaoLogin: 소셜 계정이 존재하지 않는 사용자 계정을 참조합니다.");
                    return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인할 수 없습니다.");
                });
        // 탈퇴·비활성 회원은 카카오 인증이 성공해도 서비스 로그인을 허용 X
        if (!"ACTIVE".equals(user.getStatus())) {
            log.warn("AuthService.processKakaoLogin: 비활성 또는 탈퇴 계정의 로그인을 거부했습니다.");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인할 수 없습니다.");
        }

        // 마지막 로그인 성공 시각을 갱신
        socialAccount.markLogin(OffsetDateTime.now(ZoneOffset.UTC));
        return KakaoLoginDecision.existingMember(user.getUserId(), kakaoUser);
        } finally {
            log.info("AuthService.processKakaoLogin end");
        }
    }

    @Transactional
    public RegisteredMember signup(SignupRequest request) {
        PendingSignupTicketService.PendingSignupProfile kakaoProfile =
                pendingSignupTicketService.getProfile(request.signupTicket());
        String name = request.name().trim();
        String phoneNumber = normalizePhone(request.phone());
        
        if (kakaoProfile.email() == null || kakaoProfile.email().isBlank()) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED,
                    "카카오에서 이메일 정보를 제공하지 않았습니다.");
        }
        if (socialAccountRepository.findByProviderAndProviderUserId("KAKAO", kakaoProfile.providerUserId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT
                                            , "Kakao account is already linked");
        }
        if (userAccountRepository.existsByEmailIgnoreCase(kakaoProfile.email().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT
                                            , "Email is already registered");
        }

        // V1 - roster db와 대조해 비교 및 추가 입력
        verifyMemberRoster(name, phoneNumber);

        Role baseRole = roleRepository.findByCode("LAY")
                .orElseThrow(() -> new IllegalStateException("Default LAY role is missing"));

        UserAccount user = userAccountRepository.save(new UserAccount(
                name,
                kakaoProfile.email().trim(),
                request.birth(),
                phoneNumber,
                baseRole.getRoleId()
        ));

        CommunityUnit primaryUnit = communityUnitRepository
                .findAllByUnitTypeAndStatusOrderByUnitNameAsc(UnitType.CELL, UnitStatus.ACTIVE)
                .stream()
                .filter(unit -> unit.getUnitId().equals(request.unitId()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected cell is not active"));

        List<UnitMembership> memberships = new ArrayList<>();
        memberships.add(new UnitMembership(user.getUserId(), primaryUnit.getUnitId(), "PRIMARY"));

        List<String> requestedTeamNames = request.teamNames() == null ? List.of() : request.teamNames();
        Set<String> uniqueTeamNames = new HashSet<>(requestedTeamNames);
        if (uniqueTeamNames.size() != requestedTeamNames.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate ministry team selection");
        }
        if (!uniqueTeamNames.isEmpty()) {
            List<CommunityUnit> activeMinistries = communityUnitRepository
                    .findAllByUnitTypeAndStatusOrderByUnitNameAsc(UnitType.MINISTRY, UnitStatus.ACTIVE);
            for (String teamName : uniqueTeamNames) {
                CommunityUnit ministry = activeMinistries.stream()
                        .filter(unit -> unit.getUnitName().equals(teamName))
                        .findFirst()
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, "Selected ministry team is not active"));
                memberships.add(new UnitMembership(user.getUserId(), ministry.getUnitId(), "MINISTRY"));
            }
        }
        unitMembershipRepository.saveAll(memberships);
        socialAccountRepository.save(new SocialAccount(
                user.getUserId(), "KAKAO", kakaoProfile.providerUserId(), kakaoProfile.email()
        ));
        deleteSignupTicketAfterCommit(request.signupTicket());
        return new RegisteredMember(user.getUserId(), user.getName(), baseRole.getCode());
    }

    private void verifyMemberRoster(String name, String phoneNumber) {
        // TODO: 명단 데이터 소스와 대조 규칙이 확정되면 이름·전화번호 검증을 구현한다.
    }

    private String normalizePhone(String phoneNumber) {
        String digits = phoneNumber.replaceAll("\\D", "");
        if (digits.startsWith("82")) digits = "0" + digits.substring(2);
        if (!digits.matches("01[0-9]{8,9}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid mobile phone number");
        }
        return digits;
    }

    private void deleteSignupTicketAfterCommit(String ticket) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    pendingSignupTicketService.delete(ticket);
                }
            });
        } else {
            pendingSignupTicketService.delete(ticket);
        }
    }

    public record RegisteredMember(Long userId, String name, String role) { }

    public record KakaoLoginDecision(
            boolean signupRequired,
            Long userId,
            KakaoUserInfo kakaoUserInfo,
            String signupTicket
    ) {
        // 신규 가입 흐름에 필요한 카카오 프로필 정보를 전달
        static KakaoLoginDecision signupRequired(KakaoUserInfo info, String ticket) {
            return new KakaoLoginDecision(true, null, info, ticket);
        }

        // 기존 회원 - user_id를 전달해 JWT 토큰을 발급할 수 있음
        static KakaoLoginDecision existingMember(Long userId, KakaoUserInfo info) {
            return new KakaoLoginDecision(false, userId, info, null);
        }
    }
}





