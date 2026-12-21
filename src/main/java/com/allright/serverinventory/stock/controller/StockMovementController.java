package com.allright.serverinventory.stock.controller;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.RoleGuard;
import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.response.PageQuery;
import com.allright.serverinventory.global.response.PageResponse;
import com.allright.serverinventory.stock.controller.docs.StockMovementControllerDocs;
import com.allright.serverinventory.stock.domain.MovementType;
import com.allright.serverinventory.stock.dto.StockMovementExportFile;
import com.allright.serverinventory.stock.dto.response.StockMovementResponse;
import com.allright.serverinventory.stock.dto.StockMovementSearchCondition;
import com.allright.serverinventory.stock.dto.StockMovementSort;
import com.allright.serverinventory.stock.service.StockMovementQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/inventory/stock-movements")
public class StockMovementController implements StockMovementControllerDocs {

    private final StockMovementQueryService stockMovementQueryService;

    @Override
    @GetMapping
    public PageResponse<StockMovementResponse> getMovements(
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String sku,
            @RequestParam(required = false) List<String> warehouseCodes,
            @RequestParam(required = false) List<MovementType> types,
            @RequestParam(required = false) String sourceNo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String sort) {
        Tenancy tenancy = Tenancy.of(tenancyType, tenancyCode);
        return stockMovementQueryService.getMovements(
                new StockMovementSearchCondition(keyword, sku, warehouseCodes, types, sourceNo, from, to),
                StockMovementSort.parse(sort),
                PageQuery.of(page, size),
                tenancy);
    }

    @Override
    @GetMapping("/{id}")
    public StockMovementResponse getMovement(
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @PathVariable Long id) {
        return stockMovementQueryService.getMovement(id, Tenancy.of(tenancyType, tenancyCode));
    }

    @Override
    @GetMapping("/me")
    public PageResponse<StockMovementResponse> getMyMovements(
            @RequestHeader(value = AuthHeaders.EMPLOYEE_NUMBER, required = false) String employeeNumber,
            @RequestHeader(value = AuthHeaders.ROLE, required = false) String role,
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String sku,
            @RequestParam(required = false) List<MovementType> types,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        RoleGuard.requireBranchMember(role);
        Tenancy tenancy = Tenancy.of(tenancyType, tenancyCode);
        return stockMovementQueryService.getMyMovements(
                new StockMovementSearchCondition(keyword, sku, null, types, null, from, to),
                employeeNumber,
                PageQuery.of(page, size),
                tenancy);
    }

    @Override
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportMovements(
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String sku,
            @RequestParam(required = false) List<String> warehouseCodes,
            @RequestParam(required = false) List<MovementType> types,
            @RequestParam(required = false) String sourceNo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String sort) {
        Tenancy tenancy = Tenancy.of(tenancyType, tenancyCode);
        StockMovementExportFile file = stockMovementQueryService.exportMovements(
                new StockMovementSearchCondition(keyword, sku, warehouseCodes, types, sourceNo, from, to),
                StockMovementSort.parse(sort),
                tenancy);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .body(file.content());
    }
}
