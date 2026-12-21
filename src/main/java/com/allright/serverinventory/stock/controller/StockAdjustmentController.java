package com.allright.serverinventory.stock.controller;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.RoleGuard;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.stock.controller.docs.StockAdjustmentControllerDocs;
import com.allright.serverinventory.stock.dto.request.StockAdjustmentRequest;
import com.allright.serverinventory.stock.dto.response.StockAdjustmentResponse;
import com.allright.serverinventory.stock.service.StockCommandService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/inventory/stock-adjustments")
public class StockAdjustmentController implements StockAdjustmentControllerDocs {

    private final StockCommandService stockCommandService;

    @Override
    @PostMapping
    public StockAdjustmentResponse adjust(
            @RequestHeader(value = AuthHeaders.ROLE, required = false) String role,
            @RequestHeader(value = AuthHeaders.EMPLOYEE_NUMBER, required = false) String employeeNumber,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody StockAdjustmentRequest request) {
        RoleGuard.requireWarehouseManager(role);
        if (employeeNumber == null || employeeNumber.isBlank()) {
            throw new BusinessException(CommonErrorCode.UNAUTHENTICATED);
        }
        return stockCommandService.adjust(idempotencyKey, employeeNumber, request);
    }
}
