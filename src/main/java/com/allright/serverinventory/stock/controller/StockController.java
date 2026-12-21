package com.allright.serverinventory.stock.controller;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.RoleGuard;
import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.response.PageQuery;
import com.allright.serverinventory.global.response.PageResponse;
import com.allright.serverinventory.stock.controller.docs.StockControllerDocs;
import com.allright.serverinventory.stock.domain.StockStatus;
import com.allright.serverinventory.stock.dto.StockSearchCondition;
import com.allright.serverinventory.stock.dto.StockSort;
import com.allright.serverinventory.stock.dto.request.StockThresholdRequest;
import com.allright.serverinventory.stock.dto.response.StockItemDetailResponse;
import com.allright.serverinventory.stock.dto.response.StockResponse;
import com.allright.serverinventory.stock.dto.response.StockSummaryResponse;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.stock.service.StockQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/inventory/stocks")
public class StockController implements StockControllerDocs {

    private final StockQueryService stockQueryService;
    private final StockCommandService stockCommandService;

    @Override
    @GetMapping
    public PageResponse<StockResponse> getStocks(
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) List<String> warehouseCodes,
            @RequestParam(required = false) List<StockStatus> status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        Tenancy tenancy = Tenancy.of(tenancyType, tenancyCode);
        return stockQueryService.getStocks(
                new StockSearchCondition(keyword, warehouseCodes, status),
                StockSort.parse(sort),
                PageQuery.of(page, size),
                tenancy);
    }

    @Override
    @GetMapping("/summary")
    public StockSummaryResponse getSummary(
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @RequestParam(required = false) List<String> warehouseCodes) {
        return stockQueryService.getSummary(warehouseCodes, Tenancy.of(tenancyType, tenancyCode));
    }

    @Override
    @GetMapping("/items/{sku}")
    public StockItemDetailResponse getItemDetail(
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @PathVariable String sku,
            @RequestParam(required = false) String warehouseCode) {
        return stockQueryService.getItemDetail(sku, warehouseCode, Tenancy.of(tenancyType, tenancyCode));
    }

    @Override
    @GetMapping("/{sku}/{warehouseCode}")
    public StockResponse getStock(
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @PathVariable String sku,
            @PathVariable String warehouseCode) {
        return stockQueryService.getStock(sku, warehouseCode, Tenancy.of(tenancyType, tenancyCode));
    }

    @Override
    @PatchMapping("/{sku}/{warehouseCode}/thresholds")
    public StockResponse updateThresholds(
            @RequestHeader(value = AuthHeaders.ROLE, required = false) String role,
            @PathVariable String sku,
            @PathVariable String warehouseCode,
            @Valid @RequestBody StockThresholdRequest request) {
        RoleGuard.requireWarehouseManager(role);
        return stockCommandService.updateThresholds(sku, warehouseCode, request);
    }
}
