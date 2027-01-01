package com.ubique.prayer.communityunit.controller;

import com.ubique.prayer.communityunit.dto.CommunityUnitOptionResponse;
import com.ubique.prayer.communityunit.dto.CreateActiveCellRequest;
import com.ubique.prayer.communityunit.dto.ModifyCellRequest;
import com.ubique.prayer.communityunit.service.CommunityUnitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/community-units")
@Tag(name = "커뮤니티 조직", description = "셀,팀, 목회자 등 유비크 유닛 조회와 관리 API")
public class CommunityUnitController {

    private final CommunityUnitService communityUnitService;

    public CommunityUnitController(CommunityUnitService communityUnitService) {
        this.communityUnitService = communityUnitService;
    }

    @GetMapping("/cells")
    @Operation(summary = "활성 셀 목록 조회", description = "가입 및 기도제목 작성 화면에서 선택할 수 있는 활성 셀을 이름순으로 반환합니다.")
    @ApiResponse(responseCode = "200", description = "활성 셀 목록")
    public ResponseEntity<List<CommunityUnitOptionResponse>> getActiveCells() {
        return ResponseEntity.ok(communityUnitService.getActiveCells());
    }

    @GetMapping("/teams")
    @Operation(summary = "활성 팀 목록 조회", description = "관리자가 등록한 활성 팀을 이름순으로 반환합니다.")
    @ApiResponse(responseCode = "200", description = "활성 팀 목록")
    public ResponseEntity<List<CommunityUnitOptionResponse>> getActiveTeams() {
        return ResponseEntity.ok(communityUnitService.getActiveTeams());
    }

    @GetMapping("/ministries")
    @Operation(summary = "활성 사역자 목록 조회", description = "가입 화면에서 선택할 수 있는 활성 사역자를 이름순으로 반환합니다.")
    @ApiResponse(responseCode = "200", description = "활성 사역자 목록")
    public ResponseEntity<List<CommunityUnitOptionResponse>> getActiveMinistries() {
        return ResponseEntity.ok(communityUnitService.getActiveMinistries());
    }

    @PostMapping("/cells/create")
    @Operation(
            summary = "활성 셀 추가",
            description = "새 활성 셀을 등록합니다. 셀 이름은 활성 셀 안에서 중복될 수 없으며, 셀 분류는 S/A/B/C 중 하나여야 합니다.",
            security = @SecurityRequirement(name = "AdminBearer"))
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "셀 등록 성공"),
            @ApiResponse(responseCode = "400", description = "요청 값 누락 또는 형식 오류"),
            @ApiResponse(responseCode = "401", description = "인증되지 않은 요청"),
            @ApiResponse(responseCode = "403", description = "관리자 권한 없음"),
            @ApiResponse(responseCode = "409", description = "같은 이름의 활성 셀이 이미 존재")
    })
    public ResponseEntity<CommunityUnitOptionResponse> createActiveCell(
            @Valid @RequestBody CreateActiveCellRequest request
    ) {
        CommunityUnitOptionResponse createdCell = communityUnitService.createActiveCell(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(createdCell);
    }

    @PostMapping("/cells/modify")
    @Operation(
            summary = "활성 셀 정보 수정",
            description = "unitId로 지정한 활성 셀의 이름, 셀 분류, 설명을 수정합니다.",
            security = @SecurityRequirement(name = "AdminBearer"))
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "셀 수정 성공"),
            @ApiResponse(responseCode = "400", description = "요청 값 누락 또는 형식 오류"),
            @ApiResponse(responseCode = "401", description = "인증되지 않은 요청"),
            @ApiResponse(responseCode = "403", description = "관리자 권한 없음"),
            @ApiResponse(responseCode = "404", description = "활성 셀을 찾을 수 없음"),
            @ApiResponse(responseCode = "409", description = "같은 이름의 활성 셀이 이미 존재")
    })
    public ResponseEntity<CommunityUnitOptionResponse> modifyCell(
            @Valid @RequestBody ModifyCellRequest request
    ) {
        return ResponseEntity.ok(communityUnitService.modifyCell(request));
    }

    @DeleteMapping("/cells/{unitId}")
    @Operation(
            summary = "셀 비활성화",
            description = "셀을 실제 삭제하지 않고 INACTIVE 상태로 변경합니다. 기존 소속과 기도글 참조는 보존됩니다.",
            security = @SecurityRequirement(name = "AdminBearer"))
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "셀 비활성화 성공"),
            @ApiResponse(responseCode = "401", description = "인증되지 않은 요청"),
            @ApiResponse(responseCode = "403", description = "관리자 권한 없음"),
            @ApiResponse(responseCode = "404", description = "활성 셀을 찾을 수 없음")
    })
    public ResponseEntity<Void> deactivateCell(
            @Parameter(description = "비활성화할 셀의 unitId", example = "10") @PathVariable long unitId) {
        communityUnitService.deactivateCell(unitId);
        return ResponseEntity.noContent().build();
    }
}
