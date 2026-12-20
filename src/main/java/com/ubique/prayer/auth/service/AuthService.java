package com.ubique.prayer.auth.service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

import com.ubique.prayer.auth.domain.Role;
import com.ubique.prayer.auth.domain.SocialAccount;
import com.ubique.prayer.auth.domain.UnitMembership;
import com.ubique.prayer.auth.domain.User;
import com.ubique.prayer.auth.domain.UserRole;
import com.ubique.prayer.auth.domain.UserRoleRosterRecord;
import com.ubique.prayer.auth.domain.UserRosterRecord;
import com.ubique.prayer.auth.oauth.KakaoUserInfo;
import com.ubique.prayer.auth.repository.RoleRepository;
import com.ubique.prayer.auth.repository.SocialAccountRepository;
import com.ubique.prayer.auth.repository.UnitMembershipRepository;
import com.ubique.prayer.auth.repository.UserRepository;
import com.ubique.prayer.auth.repository.UserRosterRepository;
import com.ubique.prayer.auth.repository.UnitMembershipRosterRepository;
import com.ubique.prayer.auth.repository.UserRoleRepository;
import com.ubique.prayer.auth.repository.UserRoleRosterRepository;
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
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UnitMembershipRepository unitMembershipRepository;
    private final CommunityUnitRepository communityUnitRepository;
    private final PendingSignupTicketService pendingSignupTicketService;
    private final UserRosterRepository userRosterRepository;
    private final UnitMembershipRosterRepository unitMembershipRosterRepository;
    private final UserRoleRepository userRoleRepository;
    private final UserRoleRosterRepository userRoleRosterRepository;

    public AuthService(
            SocialAccountRepository socialAccountRepository,
            UserRepository userRepository,
            RoleRepository roleRepository,
            UnitMembershipRepository unitMembershipRepository,
            CommunityUnitRepository communityUnitRepository,
            PendingSignupTicketService pendingSignupTicketService,
            UserRosterRepository userRosterRepository,
            UnitMembershipRosterRepository unitMembershipRosterRepository,
            UserRoleRepository userRoleRepository,
            UserRoleRosterRepository userRoleRosterRepository
    ) {
        this.socialAccountRepository = socialAccountRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.unitMembershipRepository = unitMembershipRepository;
        this.communityUnitRepository = communityUnitRepository;
        this.pendingSignupTicketService = pendingSignupTicketService;
        this.userRosterRepository = userRosterRepository;
        this.unitMembershipRosterRepository = unitMembershipRosterRepository;
        this.userRoleRepository = userRoleRepository;
        this.userRoleRosterRepository = userRoleRosterRepository;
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

        // 연결된 계정이 있으면
        // user의 id로 회원여부를 조회
        User user = userRepository.findById(socialAccount.getUserId())
                .orElseThrow(() -> {
                    log.error("AuthService.processKakaoLogin: 소셜 계정이 존재하지 않는 사용자 계정을 참조합니다.");
                    return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인할 수 없습니다.(소셜 계정 미존재)");
                });
        // status가 active가 아닌 user는 로그인을 허용 X
        if (!"ACTIVE".equals(user.getStatus())) {
            log.warn("AuthService.processKakaoLogin: 비활성 또는 탈퇴 계정의 로그인을 거부했습니다.");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인할 수 없습니다.(활성화되지 않은 사용자)");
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

        // 클라이언트가 준 ticket으로 profile 확인
        PendingSignupTicketService.PendingSignupProfile kakaoProfile =
                pendingSignupTicketService.getProfile(request.signupTicket());

        String name = request.name().trim();
        LocalDate birth = request.birth();
        String phoneNumber = normalizePhoneNumber(request.phoneNumber());
        String email = kakaoProfile.email();
        // 유효성 체크 - email
        if ( email == null ) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED
                                            , "카카오에서 이메일 정보를 제공하지 않았습니다.");
        }
        email = email.trim();
        if ( email.isBlank() ) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED
                                            , "카카오에서 이메일 정보가 유효하지 않습니다.");
        }
        if ( userRepository.existsByEmailIgnoreCase(email) ) {
            throw new ResponseStatusException(HttpStatus.CONFLICT
                                            , "이미 회원가입된 이메일입니다.");
        }

        // 유효성 체크 - 기회원 여부
        if ( socialAccountRepository.findByProviderAndProviderUserId("KAKAO"
                                                                    , kakaoProfile.providerUserId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT
                                            , "카카오로 회원가입한 회원입니다.");
        }

        // 유효성 체크 - 유비크 소속 여부
        // V1 - roster db와 대조해 비교 및 추가 입력
        UserRosterRecord rosterUser = verifyUserRoster(name, birth, phoneNumber);

        // TODO : 평신도 외에는 어떻게 변경할 것인가?
        // role - 평신도로 기본 세팅
        Role baseRole = roleRepository.findByCode("LAY")
                                      .orElseThrow(() -> new IllegalStateException("Default LAY role is missing"));
        // 회원가입 - create user
        User user = userRepository.save(new User(name
                                               , rosterUser.userNameSuffix()
                                               , email
                                               , birth
                                               , phoneNumber
                                               , baseRole.getRoleId()
                                                 )
                                        );

        // 회원가입 - create unit_membership
        List<UnitMembership> memberships = new ArrayList<>();   // unit_memberships에 넣을 리스트
        // 유효성 체크
        // rosterUser의 user_name, user_name_suffix를 가지고 unit_memberships_roster를 조회
        log.debug("rosterUser check: userName={}, userNameSuffix={}"
                , rosterUser.userName()
                , rosterUser.userNameSuffix());
        List<Long> rosterUnitIds = unitMembershipRosterRepository.findUnitIds(rosterUser.userName()
                                                                             ,rosterUser.userNameSuffix()
                                                                             );
        log.debug("rosterUnitMembership check: rosterUnitIds={}"
                , rosterUnitIds.toString());

        // 1-1. 셀(단건, 필수)
        // 1-1-1. community_units와 정합성 체크
        CommunityUnit primaryUnit = communityUnitRepository.findAllByUnitTypeAndStatusOrderByUnitNameAsc(UnitType.CELL
                                                                                                       , UnitStatus.ACTIVE)
                                    .stream()
        // 1-1-2. 클라이언트가 보내온 셀 정보(셀의 unit_id)와 맞는지 대사
                                    .filter(unit -> unit.getUnitId().equals(request.cellId()))
        // 1-1-3. unit_memberships_roster와 정합성 체크
                                    .filter(unit -> rosterUnitIds.contains(unit.getUnitId()))
                                    .findFirst()
                                    .orElseThrow(() -> new ResponseStatusException(
                                            HttpStatus.BAD_REQUEST, "셀 명단에 없는 셀원입니다. 소속셀을 확인해주세요."));
        memberships.add(new UnitMembership(user.getUserId()
                                         , primaryUnit.getUnitId()
                                         , "PRIMARY"));
        // 1-2. 팀(다건, 선택)
        // 1-2-1. 클라이언트가 보내온 팀 리스트 확인
        List<Long> requestedTeamIds = request.teamIds() == null ? List.of() : request.teamIds();
        Set<Long> uniqueTeamIds = new LinkedHashSet<>(requestedTeamIds);
        if (!uniqueTeamIds.isEmpty()) {
            // 1-2-2. community_units와 정합성 체크
            List<CommunityUnit> activeMinistries = communityUnitRepository.findAllByUnitTypeAndStatusOrderByUnitNameAsc(UnitType.MINISTRY
                                                                                                                      , UnitStatus.ACTIVE);
            // 안맞으면 skip(별도 에러 X)
            for (Long teamId : uniqueTeamIds) {
                // 1-2-3. unit_memberships_roster과 대조
                CommunityUnit ministry = activeMinistries.stream()
                        .filter(unit -> unit.getUnitId().equals(teamId))
                        .filter(unit -> rosterUnitIds.contains(unit.getUnitId()))
                        .findFirst()
                        .orElse(null);
                if (ministry != null) {
                    memberships.add(new UnitMembership(user.getUserId(), ministry.getUnitId(), "MINISTRY"));
                }
            }
        }
        // 목록에 넣은 후 saveAll 처리
        unitMembershipRepository.saveAll(memberships);

        // 회원가입 - create user_role
        // memberships 데이터를 기반으로 role 생성
        List<UserRole> userRoles = memberships.stream()
                                              // 1. user_role_roster 유효성 검증
                                              .flatMap(membership -> userRoleRosterRepository.findByUserNameAndSuffixAndUnitId(user.getName()
                                                                                                                                           , user.getNameSuffix()
                                                                                                                                           , membership.getUnitId())
                                              .stream()
                                              // 2. role 유효성 검증
                                              .map(rosterRole
                                                    -> { Role role = roleRepository.findByCode(rosterRole.code())
                                                                                   .orElseThrow(() -> new IllegalStateException("Role Code가 유효하지 않습니다. 관리자에게 문의하세요." + rosterRole.code()));
                                                    return new UserRole(user.getUserId()
                                                                      , role.getRoleId()
                                                                      , rosterRole.unitId());
                                                }))
                                        .toList();
        if (!userRoles.isEmpty()) {
            userRoleRepository.saveAll(userRoles);
        }

        // 회원가입 - create social_account
        socialAccountRepository.save(new SocialAccount(
                user.getUserId(), "KAKAO", kakaoProfile.providerUserId(), kakaoProfile.email()
        ));
        // redis의 ticket 종료
        deleteSignupTicketAfterCommit(request.signupTicket());

        return new RegisteredMember(user.getUserId()
                                  , user.getName()
                                  , baseRole.getCode());
    }

    private UserRosterRecord verifyUserRoster(String name, LocalDate birth, String phoneNumber) {
        // 1. user_roster에 해당 이름의 user 존재 확인
        List<UserRosterRecord> rosterUsers = userRosterRepository.findAllByUserName(name);
        // 2-1. 미존재하는 경우
        if (rosterUsers.isEmpty()) {
            throw rosterMemberNotFound();
        }
        // 2-2. 단건 존재하는 경우
        if (rosterUsers.size() == 1) {
            return rosterUsers.getFirst();
        }
        // 2-3. 다건 존재하는 경우
        // 3-1. 생년원일로 추가 조회
        if (birth != null) {
            List<UserRosterRecord> birthMatches = rosterUsers.stream()
                    .filter(rosterUser -> birth.equals(rosterUser.birth()))
                    .toList();
            // 이름, 생년월일의 조합이 단건인 경우
            if (birthMatches.size() == 1) {
                return birthMatches.getFirst();
            }
            // 3-2. 휴대전화번호로 추가 조회
            if (birthMatches.size() > 1) {
                return findUniquePhoneMatch(birthMatches, phoneNumber);
            }
            throw rosterMemberNotFound();
        }
        // 3-2. 휴대전화번호로 추가 조회
        return findUniquePhoneMatch(rosterUsers, phoneNumber);
    }

    // 휴대전화번호로 roster_user 추가조회
    private UserRosterRecord findUniquePhoneMatch(List<UserRosterRecord> candidates, String phoneNumber) {
        List<UserRosterRecord> phoneMatches = candidates.stream()
                .filter(rosterUser -> rosterUser.phoneNumber() != null
                        && phoneNumber.equals(normalizePhoneNumber(rosterUser.phoneNumber())))
                .toList();
        if (phoneMatches.size() == 1) {
            return phoneMatches.getFirst();
        }
        throw rosterMemberNotFound();
    }

    private ResponseStatusException rosterMemberNotFound() {
        return new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "존재하지 않는 유비크원입니다. 관리자에게 문의하세요."
        );
    }

    // 휴대폰번호 정규화
    private String normalizePhoneNumber(String phoneNumber) {
        String digits = phoneNumber.replaceAll("\\D", "");
        if (digits.startsWith("82")) digits = "0" + digits.substring(2);
        if (!digits.matches("01[0-9]{8,9}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid mobile phone number");
        }
        return digits;
    }

    //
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

    public record KakaoLoginDecision( boolean signupRequired
                                    , Long userId
                                    , KakaoUserInfo kakaoUserInfo
                                    , String signupTicket
                                    ) {
        // 신규 회원 - 카카오 프로필 정보를 전달
        static KakaoLoginDecision signupRequired(KakaoUserInfo info, String ticket) {
            return new KakaoLoginDecision(true, null, info, ticket);
        }

        // 기존 회원 - user_id를 전달해 JWT 토큰을 발급
        static KakaoLoginDecision existingMember(Long userId, KakaoUserInfo info) {
            return new KakaoLoginDecision(false, userId, info, null);
        }
    }
}
