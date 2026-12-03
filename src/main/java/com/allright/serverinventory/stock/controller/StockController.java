package com.allright.serverinventory.stock.controller;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.stock.controller.docs.StockControllerDocs;
import com.allright.serverinventory.stock.dto.StockResponse;
import com.allright.serverinventory.stock.service.StockQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/inventory/stocks")
public class StockController implements StockControllerDocs {

    private final StockQueryService stockQueryService;

    @Override
    @GetMapping("/{sku}/{warehouseCode}")
    public StockResponse getStock(
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @PathVariable String sku,
            @PathVariable String warehouseCode) {
        return stockQueryService.getStock(sku, warehouseCode, Tenancy.of(tenancyType, tenancyCode));
    }
}
