package com.allright.serverinventory.stock.dto;

import com.allright.serverinventory.stock.domain.StockMovement;

import java.util.List;

public record StockCommandResponse(List<Long> movementIds, List<StockView> stocks) {

    public record StockView(String sku, String warehouseCode, int currentQuantity) {
    }

    public static StockCommandResponse from(List<StockMovement> movements) {
        return new StockCommandResponse(
                movements.stream().map(StockMovement::getId).toList(),
                movements.stream()
                        .map(m -> new StockView(m.getSku(), m.getWarehouseCode(), m.getBalanceAfter()))
                        .toList());
    }
}
