package com.allright.serverinventory.stock.controller;

import com.allright.serverinventory.stock.controller.docs.InternalStockControllerDocs;
import com.allright.serverinventory.stock.dto.request.StockAvailabilityRequest;
import com.allright.serverinventory.stock.dto.request.StockCommandRequest;
import com.allright.serverinventory.stock.dto.response.DailyStockMovementResponse;
import com.allright.serverinventory.stock.dto.response.StockAvailabilityResponse;
import com.allright.serverinventory.stock.dto.response.StockCommandResponse;
import com.allright.serverinventory.stock.dto.response.StockReservationResponse;
import com.allright.serverinventory.stock.dto.response.StockSummaryResponse;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.stock.service.StockMovementQueryService;
import com.allright.serverinventory.stock.service.StockQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/internal/stocks")
@RequiredArgsConstructor
public class InternalStockController implements InternalStockControllerDocs {

    private final StockCommandService stockCommandService;
    private final StockQueryService stockQueryService;
    private final StockMovementQueryService stockMovementQueryService;

    @Override
    @PostMapping("/increase")
    public StockCommandResponse increase(@Valid @RequestBody StockCommandRequest request) {
        return stockCommandService.increase(request);
    }

    @Override
    @PostMapping("/decrease")
    public StockCommandResponse decrease(@Valid @RequestBody StockCommandRequest request) {
        return stockCommandService.decrease(request);
    }

    @Override
    @GetMapping("/commands/{commandId}")
    public StockCommandResponse getCommand(@PathVariable String commandId) {
        return stockCommandService.getCommand(commandId);
    }

    @Override
    @PostMapping("/availability")
    public StockAvailabilityResponse getAvailability(@Valid @RequestBody StockAvailabilityRequest request) {
        return stockQueryService.getAvailability(request);
    }

    @Override
    @GetMapping("/summary")
    public StockSummaryResponse getInternalSummary(@RequestParam(required = false) String branchCode) {
        return stockQueryService.getInternalSummary(branchCode);
    }

    @Override
    @GetMapping("/movements/daily")
    public DailyStockMovementResponse getDailyMovements(
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return stockMovementQueryService.getDailyMovements(from, to);
    }

    @Override
    @PostMapping("/reserve")
    public StockReservationResponse reserve(@Valid @RequestBody StockCommandRequest request) {
        return stockCommandService.reserve(request);
    }

    @Override
    @PostMapping("/release")
    public StockReservationResponse release(@Valid @RequestBody StockCommandRequest request) {
        return stockCommandService.release(request);
    }

    @Override
    @PostMapping("/ship-reserved")
    public StockCommandResponse shipReserved(@Valid @RequestBody StockCommandRequest request) {
        return stockCommandService.shipReserved(request);
    }
}
