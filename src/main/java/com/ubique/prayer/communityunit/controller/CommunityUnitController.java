package com.ubique.prayer.communityunit.controller;

import com.ubique.prayer.communityunit.dto.CommunityUnitOptionResponse;
import com.ubique.prayer.communityunit.dto.CreateActiveCellRequest;
import com.ubique.prayer.communityunit.dto.ModifyCellRequest;
import com.ubique.prayer.communityunit.service.CommunityUnitService;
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
public class CommunityUnitController {

    private final CommunityUnitService communityUnitService;

    public CommunityUnitController(CommunityUnitService communityUnitService) {
        this.communityUnitService = communityUnitService;
    }

    @GetMapping("/cells")
    public ResponseEntity<List<CommunityUnitOptionResponse>> getActiveCells() {
        return ResponseEntity.ok(communityUnitService.getActiveCells());
    }

    @GetMapping("/ministries")
    public ResponseEntity<List<CommunityUnitOptionResponse>> getActiveMinistries() {
        return ResponseEntity.ok(communityUnitService.getActiveMinistries());
    }

    @PostMapping("/cells/create")
    public ResponseEntity<CommunityUnitOptionResponse> createActiveCell(
            @Valid @RequestBody CreateActiveCellRequest request
    ) {
        CommunityUnitOptionResponse createdCell = communityUnitService.createActiveCell(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(createdCell);
    }

    @PostMapping("/cells/modify")
    public ResponseEntity<CommunityUnitOptionResponse> modifyCell(
            @Valid @RequestBody ModifyCellRequest request
    ) {
        return ResponseEntity.ok(communityUnitService.modifyCell(request));
    }

    @DeleteMapping("/cells/{unitId}")
    public ResponseEntity<Void> deactivateCell(@PathVariable long unitId) {
        communityUnitService.deactivateCell(unitId);
        return ResponseEntity.noContent().build();
    }
}
