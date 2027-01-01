package com.ubique.prayer.auth.controller;

import com.ubique.prayer.auth.dto.AdminLoginRequest;
import com.ubique.prayer.auth.dto.AdminLoginResponse;
import com.ubique.prayer.auth.service.AdminService;
import com.ubique.prayer.auth.service.AdminJwtTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import com.ubique.prayer.communityunit.dto.AdminCommunityUnitResponse;
import com.ubique.prayer.communityunit.service.CommunityUnitService;
import com.ubique.prayer.communityunit.service.CommunityUnitCsvParser;
import com.ubique.prayer.communityunit.dto.CreateCommunityUnitRequest;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/admin")
@ConditionalOnProperty(name = "app.admin.enabled", havingValue = "true")
@Tag(name = "관리자 조직 관리", description = "관리자 로그인, 커뮤니티 조직 조회·등록 및 CSV 일괄 등록 API")
public class AdminController {
    private static final Logger log = LoggerFactory.getLogger(AdminController.class);
    private final AdminService adminService;
    private final CommunityUnitService communityUnitService;
    private final CommunityUnitCsvParser csvParser;

    public AdminController(AdminService adminService, CommunityUnitService communityUnitService,
                           CommunityUnitCsvParser csvParser) {
        this.adminService = adminService;
        this.communityUnitService = communityUnitService;
        this.csvParser = csvParser;
    }

    @PostMapping("/login")
    @Operation(summary = "관리자 로그인", description = "설정된 관리자 계정을 확인하고 15분 유효한 관리자 access token을 발급합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "관리자 로그인 성공"),
            @ApiResponse(responseCode = "401", description = "아이디 또는 비밀번호 불일치"),
            @ApiResponse(responseCode = "503", description = "관리자 로그인 계정 설정 누락")
    })
    public ResponseEntity<AdminLoginResponse> login(@Valid @RequestBody AdminLoginRequest request) {
        log.debug("Admin login endpoint reached");
        try {
            AdminJwtTokenService.IssuedAdminToken token =
                    adminService.login(request.username()
                                         , request.password());
            return ResponseEntity.ok(new AdminLoginResponse("Bearer", token.accessToken(), token.expiresIn()));
        } finally {
            log.debug("Admin login request completed");
        }
    }

    @GetMapping("/community-units")
    @Operation(summary = "전체 커뮤니티 조직 조회", description = "셀·새가족 그룹·사역자·중보기도·팀의 활성 및 비활성 조직을 모두 반환합니다.",
            security = @SecurityRequirement(name = "AdminBearer"))
    @ApiResponse(responseCode = "200", description = "전체 커뮤니티 조직 목록")
    public ResponseEntity<List<AdminCommunityUnitResponse>> getCommunityUnits() {
        return ResponseEntity.ok(communityUnitService.getAllUnits());
    }

    @PostMapping("/community-units")
    @Operation(summary = "커뮤니티 조직 추가", description = "활성 조직을 추가합니다. CELL은 cellCategory가 필요하고 그 외 유형은 null이어야 합니다.",
            security = @SecurityRequirement(name = "AdminBearer"))
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "조직 등록 성공"),
            @ApiResponse(responseCode = "400", description = "유형·이름·셀 분류 값 오류"),
            @ApiResponse(responseCode = "401", description = "인증되지 않은 요청"),
            @ApiResponse(responseCode = "403", description = "관리자 권한 없음"),
            @ApiResponse(responseCode = "409", description = "같은 유형의 활성 조직이 이미 존재")
    })
    public ResponseEntity<AdminCommunityUnitResponse> createCommunityUnit(
            @Valid @RequestBody CreateCommunityUnitRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(communityUnitService.createUnit(request));
    }

    @PostMapping(value = "/community-units/import", consumes = "multipart/form-data")
    @Operation(summary = "CSV로 커뮤니티 조직 일괄 등록",
            description = "UTF-8 CSV 파일을 등록합니다. 헤더는 unitType,name,cellCategory,description이며 모든 행이 유효해야 등록됩니다. 파일은 2MB 이하입니다.",
            security = @SecurityRequirement(name = "AdminBearer"))
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "CSV 행 등록 성공"),
            @ApiResponse(responseCode = "400", description = "CSV 헤더·행·파일 형식 오류"),
            @ApiResponse(responseCode = "401", description = "인증되지 않은 요청"),
            @ApiResponse(responseCode = "403", description = "관리자 권한 없음"),
            @ApiResponse(responseCode = "409", description = "이미 존재하는 활성 조직 포함"),
            @ApiResponse(responseCode = "413", description = "CSV 파일이 2MB 초과")
    })
    public ResponseEntity<List<AdminCommunityUnitResponse>> importCommunityUnits(
            @Parameter(description = "unitType,name,cellCategory,description 헤더가 있는 UTF-8 CSV 파일(최대 2MB)", required = true)
            @RequestPart("file") MultipartFile file) {
        if (file.isEmpty()) throw new org.springframework.web.server.ResponseStatusException(
                HttpStatus.BAD_REQUEST, "CSV 파일이 비어 있습니다.");
        if (file.getSize() > 2 * 1024 * 1024) throw new org.springframework.web.server.ResponseStatusException(
                HttpStatus.PAYLOAD_TOO_LARGE, "CSV 파일은 2MB 이하여야 합니다.");
        try {
            List<CreateCommunityUnitRequest> requests = csvParser.parse(file.getBytes());
            return ResponseEntity.status(HttpStatus.CREATED).body(communityUnitService.createUnits(requests));
        } catch (java.io.IOException exception) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "CSV 파일을 읽을 수 없습니다.", exception);
        }
    }
}
