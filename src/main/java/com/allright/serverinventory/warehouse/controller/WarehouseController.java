package com.allright.serverinventory.warehouse.controller;

import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.dto.WarehouseResponse;
import com.allright.serverinventory.warehouse.service.WarehouseQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/warehouses")
@RequiredArgsConstructor
@Tag(name = "Warehouse", description = "창고 조회 API")
public class WarehouseController {

    private final WarehouseQueryService warehouseQueryService;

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
}
