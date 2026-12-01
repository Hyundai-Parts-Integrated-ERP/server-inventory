package com.allright.serverinventory.stock.controller;

import com.allright.serverinventory.stock.dto.StockAvailabilityRequest;
import com.allright.serverinventory.stock.dto.StockAvailabilityResponse;
import com.allright.serverinventory.stock.dto.StockCommandRequest;
import com.allright.serverinventory.stock.dto.StockCommandResponse;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.stock.service.StockQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/stocks")
@RequiredArgsConstructor
@Tag(name = "Internal Stock", description = "서비스 간 재고 반영 API (Gateway 미노출)")
public class InternalStockController {

    private final StockCommandService stockCommandService;
    private final StockQueryService stockQueryService;

    @Operation(summary = "재고 증가 + INBOUND 이력")
    @PostMapping("/increase")
    public StockCommandResponse increase(@Valid @RequestBody StockCommandRequest request) {
        return stockCommandService.increase(request);
    }

    @Operation(summary = "가용 검증 + 차감 + OUTBOUND 이력")
    @PostMapping("/decrease")
    public StockCommandResponse decrease(@Valid @RequestBody StockCommandRequest request) {
        return stockCommandService.decrease(request);
    }

    @Operation(summary = "재고 반영 명령의 커밋 여부 확인")
    @GetMapping("/commands/{commandId}")
    public StockCommandResponse getCommand(@PathVariable String commandId) {
        return stockCommandService.getCommand(commandId);
    }

    @Operation(summary = "지정 창고의 SKU별 가용 재고")
    @PostMapping("/availability")
    public StockAvailabilityResponse getAvailability(@Valid @RequestBody StockAvailabilityRequest request) {
        return stockQueryService.getAvailability(request);
    }
}
