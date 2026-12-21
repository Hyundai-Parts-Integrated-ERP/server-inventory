package com.allright.serverinventory.stock.controller;

import com.allright.serverinventory.global.auth.AuthHeaders;
import com.allright.serverinventory.global.auth.RoleGuard;
import com.allright.serverinventory.global.auth.Tenancy;
import com.allright.serverinventory.stock.controller.docs.MobileControllerDocs;
import com.allright.serverinventory.stock.dto.response.MobileSummaryResponse;
import com.allright.serverinventory.stock.service.StockQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/inventory/mobile")
public class MobileController implements MobileControllerDocs {

    private final StockQueryService stockQueryService;

    @Override
    @GetMapping("/summary")
    public MobileSummaryResponse getMobileSummary(
            @RequestHeader(value = AuthHeaders.ROLE, required = false) String role,
            @RequestHeader(value = AuthHeaders.TENANCY_TYPE, required = false) String tenancyType,
            @RequestHeader(value = AuthHeaders.TENANCY_CODE, required = false) String tenancyCode) {
        RoleGuard.requireBranchMember(role);
        return stockQueryService.getMobileSummary(Tenancy.of(tenancyType, tenancyCode));
    }
}
