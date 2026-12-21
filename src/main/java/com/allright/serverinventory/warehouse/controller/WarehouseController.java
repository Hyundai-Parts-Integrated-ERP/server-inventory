package com.allright.serverinventory.warehouse.controller;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.RoleGuard;
import com.allright.serverinventory.warehouse.controller.docs.WarehouseControllerDocs;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.dto.request.WarehouseActiveRequest;
import com.allright.serverinventory.warehouse.dto.request.WarehouseCreateRequest;
import com.allright.serverinventory.warehouse.dto.response.WarehouseResponse;
import com.allright.serverinventory.warehouse.dto.request.WarehouseUpdateRequest;
import com.allright.serverinventory.warehouse.service.WarehouseCommandService;
import com.allright.serverinventory.warehouse.service.WarehouseQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/warehouses")
@RequiredArgsConstructor
public class WarehouseController implements WarehouseControllerDocs {

    private final WarehouseQueryService warehouseQueryService;
    private final WarehouseCommandService warehouseCommandService;

    @Override
    @GetMapping
    public List<WarehouseResponse> getWarehouses(
            @RequestParam(required = false) WarehouseType type,
            @RequestParam(required = false) Boolean active) {
        return warehouseQueryService.getWarehouses(type, active);
    }

    @Override
    @GetMapping("/{code}")
    public WarehouseResponse getWarehouse(@PathVariable String code) {
        return warehouseQueryService.getWarehouse(code);
    }

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WarehouseResponse createWarehouse(
            @RequestHeader(value = AuthHeaders.ROLE, required = false) String role,
            @Valid @RequestBody WarehouseCreateRequest request) {
        RoleGuard.requireWarehouseManager(role);
        return warehouseCommandService.create(request);
    }

    @Override
    @PatchMapping("/{code}")
    public WarehouseResponse updateWarehouse(
            @RequestHeader(value = AuthHeaders.ROLE, required = false) String role,
            @PathVariable String code,
            @Valid @RequestBody WarehouseUpdateRequest request) {
        RoleGuard.requireWarehouseManager(role);
        return warehouseCommandService.update(code, request);
    }

    @Override
    @PatchMapping("/{code}/active")
    public WarehouseResponse changeActive(
            @RequestHeader(value = AuthHeaders.ROLE, required = false) String role,
            @PathVariable String code,
            @Valid @RequestBody WarehouseActiveRequest request) {
        RoleGuard.requireWarehouseManager(role);
        return warehouseCommandService.changeActive(code, request);
    }
}
