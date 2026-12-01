package com.allright.serverinventory.warehouse.controller;

import com.allright.serverinventory.warehouse.dto.WarehouseInternalResponse;
import com.allright.serverinventory.warehouse.service.WarehouseQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/warehouses")
@RequiredArgsConstructor
@Tag(name = "Internal Warehouse", description = "서비스 간 창고 검증 API (Gateway 미노출)")
public class InternalWarehouseController {

    private final WarehouseQueryService warehouseQueryService;

    @Operation(summary = "창고 활성/유형/지점 검증")
    @GetMapping("/{code}")
    public WarehouseInternalResponse getWarehouse(@PathVariable String code) {
        return warehouseQueryService.getInternalWarehouse(code);
    }
}
