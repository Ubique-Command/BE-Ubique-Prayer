package com.ubique.prayer.communityunit.service;

import java.util.List;

import com.ubique.prayer.communityunit.domain.CellCategory;
import com.ubique.prayer.communityunit.domain.CommunityUnit;
import com.ubique.prayer.communityunit.domain.UnitStatus;
import com.ubique.prayer.communityunit.domain.UnitType;
import com.ubique.prayer.communityunit.dto.CommunityUnitOptionResponse;
import com.ubique.prayer.communityunit.dto.AdminCommunityUnitResponse;
import com.ubique.prayer.communityunit.dto.CreateCommunityUnitRequest;
import com.ubique.prayer.communityunit.dto.CreateActiveCellRequest;
import com.ubique.prayer.communityunit.dto.ModifyCellRequest;
import com.ubique.prayer.communityunit.repository.CommunityUnitRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class CommunityUnitService {

    private static final Logger log = LoggerFactory.getLogger(CommunityUnitService.class);
    private final CommunityUnitRepository communityUnitRepository;

    public CommunityUnitService(CommunityUnitRepository communityUnitRepository) {
        this.communityUnitRepository = communityUnitRepository;
    }

    // 활성 셀 목록 조회
    public List<CommunityUnitOptionResponse> getActiveCells() {
        log.debug("CommunityUnitService.getActiveCells start");
        return communityUnitRepository
                .findAllByUnitTypeAndStatusOrderByUnitNameAsc(UnitType.CELL, UnitStatus.ACTIVE)
                .stream()
                .map(this::toOptionResponse)
                .toList();
    }

    public List<CommunityUnitOptionResponse> getActiveMinistries() {
        return communityUnitRepository
                .findAllByUnitTypeAndStatusOrderByUnitNameAsc(UnitType.MINISTRY, UnitStatus.ACTIVE)
                .stream()
                .map(this::toOptionResponse)
                .toList();
    }

    public List<CommunityUnitOptionResponse> getActiveTeams() {
        return communityUnitRepository
                .findAllByUnitTypeAndStatusOrderByUnitNameAsc(UnitType.TEAM, UnitStatus.ACTIVE)
                .stream()
                .map(this::toOptionResponse)
                .toList();
    }

    public List<AdminCommunityUnitResponse> getAllUnits() {
        return communityUnitRepository.findAllByOrderByUnitTypeAscUnitNameAsc().stream()
                .map(unit
                        -> new AdminCommunityUnitResponse(unit.getUnitId()
                                                        , unit.getUnitName()
                                                        , unit.getUnitCategory()
                                                        , unit.getUnitType().name()
                                                        , unit.getStatus().name()
                                                        , unit.getDescription())
                    )
                .toList();
    }

    @Transactional
    public AdminCommunityUnitResponse createUnit(CreateCommunityUnitRequest request) {
        return createUnitRecord(request);
    }

    @Transactional
    public List<AdminCommunityUnitResponse> createUnits(List<CreateCommunityUnitRequest> requests) {
        if (requests.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "등록할 조직이 없습니다.");
        }
        return requests.stream().map(this::createUnitRecord).toList();
    }

    private AdminCommunityUnitResponse createUnitRecord(CreateCommunityUnitRequest request) {
        if ((request.unitType() == UnitType.CELL) != (request.cellCategory() != null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "셀은 분류가 필요하고, 셀 외 조직은 분류를 비워야 합니다.");
        }
        String normalizedName = request.name().trim();
        if (communityUnitRepository.existsByUnitTypeAndUnitNameIgnoreCaseAndStatus(
                request.unitType(), normalizedName, UnitStatus.ACTIVE)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "이미 같은 유형의 활성 조직이 있습니다: " + normalizedName);
        }
        CommunityUnit saved = communityUnitRepository.save(CommunityUnit.createActive(
                request.unitType(), normalizedName, request.cellCategory(), request.description()));
        return toAdminResponse(saved);
    }

    private AdminCommunityUnitResponse toAdminResponse(CommunityUnit unit) {
        return new AdminCommunityUnitResponse(unit.getUnitId(), unit.getUnitName(), unit.getUnitCategory(),
                unit.getUnitType().name(), unit.getStatus().name(), unit.getDescription());
    }

    @Transactional
    public void deactivateCell(long unitId) {
        CommunityUnit cell = communityUnitRepository.findById(unitId)
                .filter(unit -> unit.getUnitType() == UnitType.CELL && unit.getStatus() == UnitStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "활성 셀을 찾을 수 없습니다."));
        cell.deactivateCell();
    }

    // 활성 셀 생성
    @Transactional
    public CommunityUnitOptionResponse createActiveCell(CreateActiveCellRequest request) {
        log.debug("CommunityUnitService.createActiveCell start");
        String normalizedName = request.name().trim();
        if (communityUnitRepository.existsByUnitTypeAndUnitNameIgnoreCaseAndStatus(
                UnitType.CELL, normalizedName, UnitStatus.ACTIVE)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 존재하는 셀입니다.");
        }

        CommunityUnit cell = CommunityUnit.createActiveCell(
                normalizedName,
                request.cellCategory(),
                request.description()
        );
        CommunityUnit savedCell = communityUnitRepository.save(cell);
        log.info("활성화된 셀 생성: unitId={}", savedCell.getUnitId());
        return toOptionResponse(savedCell);
    }

    // 기존 활성 셀 하나의 이름·분류·설명을 변경합니다.
    @Transactional
    public CommunityUnitOptionResponse modifyCell(ModifyCellRequest request) {
        log.debug("CommunityUnitService.modifyCell start: unitId={}", request.unitId());
        CommunityUnit cell = communityUnitRepository.findById(request.unitId())
                .filter(unit -> unit.getUnitType() == UnitType.CELL
                        && unit.getStatus() == UnitStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "활성 셀을 찾을 수 없습니다."));

        String normalizedName = request.name().trim();
        if (communityUnitRepository.existsByUnitTypeAndUnitNameIgnoreCaseAndStatusAndUnitIdNot(
                UnitType.CELL, normalizedName, UnitStatus.ACTIVE, cell.getUnitId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 존재하는 셀 이름입니다.");
        }

        cell.modifyCell(normalizedName, request.cellCategory(), request.description());
        CommunityUnit savedCell = communityUnitRepository.save(cell);
        log.info("셀 정보 변경: unitId={}", savedCell.getUnitId());
        return toOptionResponse(savedCell);
    }

    private CommunityUnitOptionResponse toOptionResponse(CommunityUnit unit) {
        return new CommunityUnitOptionResponse(
                unit.getUnitId(),
                unit.getUnitName(),
                unit.getUnitCategory()
        );
    }
}
