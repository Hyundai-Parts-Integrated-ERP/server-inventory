package com.allright.serverinventory.warehouse.controller;

import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.dto.WarehouseActiveRequest;
import com.allright.serverinventory.warehouse.dto.WarehouseCreateRequest;
import com.allright.serverinventory.warehouse.dto.WarehouseResponse;
import com.allright.serverinventory.warehouse.dto.WarehouseUpdateRequest;
import com.allright.serverinventory.warehouse.service.WarehouseCommandService;
import com.allright.serverinventory.warehouse.service.WarehouseQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/warehouses")
@RequiredArgsConstructor
@Tag(name = "Warehouse", description = "창고 조회 API")
public class WarehouseController {

    private final WarehouseQueryService warehouseQueryService;
    private final WarehouseCommandService warehouseCommandService;

    @Operation(summary = "창고 목록")
    @GetMapping
    public List<WarehouseResponse> getWarehouses(
            @RequestParam(required = false) WarehouseType type,
            @RequestParam(required = false) Boolean active) {
        return warehouseQueryService.getWarehouses(type, active);
    }

    @Operation(summary = "창고 상세")
    @GetMapping("/{code}")
    public WarehouseResponse getWarehouse(@PathVariable String code) {
        return warehouseQueryService.getWarehouse(code);
    }

    // TODO: ADMIN, HQ_MANAGER 권한 검사 (공통 헤더 확정 후)
    @Operation(summary = "창고 등록")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WarehouseResponse createWarehouse(@Valid @RequestBody WarehouseCreateRequest request) {
        return warehouseCommandService.create(request);
    }

    // TODO: ADMIN, HQ_MANAGER 권한 검사 (공통 헤더 확정 후)
    @Operation(summary = "창고 수정 (이름 / 주소)")
    @PatchMapping("/{code}")
    public WarehouseResponse updateWarehouse(
            @PathVariable String code,
            @Valid @RequestBody WarehouseUpdateRequest request) {
        return warehouseCommandService.update(code, request);
    }

    // TODO: ADMIN, HQ_MANAGER 권한 검사 (공통 헤더 확정 후)
    @Operation(summary = "창고 비활성 / 해제")
    @PatchMapping("/{code}/active")
    public WarehouseResponse changeActive(
            @PathVariable String code,
            @Valid @RequestBody WarehouseActiveRequest request) {
        return warehouseCommandService.changeActive(code, request);
    }
}
