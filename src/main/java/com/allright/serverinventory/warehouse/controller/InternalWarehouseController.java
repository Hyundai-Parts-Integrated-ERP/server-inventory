package com.allright.serverinventory.warehouse.controller;

import com.allright.serverinventory.warehouse.controller.docs.InternalWarehouseControllerDocs;
import com.allright.serverinventory.warehouse.dto.response.WarehouseInternalResponse;
import com.allright.serverinventory.warehouse.service.WarehouseQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/warehouses")
@RequiredArgsConstructor
public class InternalWarehouseController implements InternalWarehouseControllerDocs {

    private final WarehouseQueryService warehouseQueryService;

    @Override
    @GetMapping("/{code}")
    public WarehouseInternalResponse getWarehouse(@PathVariable String code) {
        return warehouseQueryService.getInternalWarehouse(code);
    }
}
