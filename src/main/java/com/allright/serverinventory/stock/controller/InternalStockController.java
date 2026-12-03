package com.allright.serverinventory.stock.controller;

import com.allright.serverinventory.stock.controller.docs.InternalStockControllerDocs;
import com.allright.serverinventory.stock.dto.StockAvailabilityRequest;
import com.allright.serverinventory.stock.dto.StockAvailabilityResponse;
import com.allright.serverinventory.stock.dto.StockCommandRequest;
import com.allright.serverinventory.stock.dto.StockCommandResponse;
import com.allright.serverinventory.stock.service.StockCommandService;
import com.allright.serverinventory.stock.service.StockQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/stocks")
@RequiredArgsConstructor
public class InternalStockController implements InternalStockControllerDocs {

    private final StockCommandService stockCommandService;
    private final StockQueryService stockQueryService;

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
}
