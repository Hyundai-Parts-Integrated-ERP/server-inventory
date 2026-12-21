package com.allright.serverinventory.stock.controller;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.RoleGuard;
import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.global.exception.CommonErrorCode;
import com.allright.serverinventory.stock.controller.docs.FieldStockControllerDocs;
import com.allright.serverinventory.stock.dto.request.FieldInboundRequest;
import com.allright.serverinventory.stock.dto.request.FieldOutboundRequest;
import com.allright.serverinventory.stock.dto.response.FieldStockResponse;
import com.allright.serverinventory.stock.service.StockCommandService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/inventory/field")
public class FieldStockController implements FieldStockControllerDocs {

    private final StockCommandService stockCommandService;

    @Override
    @PostMapping("/outbound")
    public FieldStockResponse fieldOutbound(
            @RequestHeader(value = AuthHeaders.ROLE, required = false) String role,
            @RequestHeader(value = AuthHeaders.EMPLOYEE_NUMBER, required = false) String employeeNumber,
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody FieldOutboundRequest request) {
        RoleGuard.requireBranchMember(role);
        if (employeeNumber == null || employeeNumber.isBlank()) {
            throw new BusinessException(CommonErrorCode.UNAUTHENTICATED);
        }
        Tenancy tenancy = Tenancy.of(tenancyType, tenancyCode);
        return stockCommandService.fieldOutbound(idempotencyKey, employeeNumber, tenancy, request);
    }

    @Override
    @PostMapping("/inbound")
    public FieldStockResponse fieldInbound(
            @RequestHeader(value = AuthHeaders.ROLE, required = false) String role,
            @RequestHeader(value = AuthHeaders.EMPLOYEE_NUMBER, required = false) String employeeNumber,
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody FieldInboundRequest request) {
        RoleGuard.requireBranchMember(role);
        if (employeeNumber == null || employeeNumber.isBlank()) {
            throw new BusinessException(CommonErrorCode.UNAUTHENTICATED);
        }
        Tenancy tenancy = Tenancy.of(tenancyType, tenancyCode);
        return stockCommandService.fieldInbound(idempotencyKey, employeeNumber, tenancy, request);
    }
}
