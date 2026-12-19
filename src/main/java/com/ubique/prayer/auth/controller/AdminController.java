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

@RestController
@RequestMapping("/api/admin")
@ConditionalOnProperty(name = "app.admin.enabled", havingValue = "true")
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
    public ResponseEntity<List<AdminCommunityUnitResponse>> getCommunityUnits() {
        return ResponseEntity.ok(communityUnitService.getAllUnits());
    }

    @PostMapping("/community-units")
    public ResponseEntity<AdminCommunityUnitResponse> createCommunityUnit(
            @Valid @RequestBody CreateCommunityUnitRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(communityUnitService.createUnit(request));
    }

    @PostMapping(value = "/community-units/import", consumes = "multipart/form-data")
    public ResponseEntity<List<AdminCommunityUnitResponse>> importCommunityUnits(@RequestPart("file") MultipartFile file) {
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
