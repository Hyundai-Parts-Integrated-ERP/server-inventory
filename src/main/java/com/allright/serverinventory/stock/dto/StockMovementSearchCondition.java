package com.allright.serverinventory.stock.dto;

import com.allright.serverinventory.stock.domain.MovementType;

import java.time.LocalDate;
import java.util.List;

public record StockMovementSearchCondition(
        String keyword,
        String sku,
        List<String> warehouseCodes,
        List<MovementType> types,
        String sourceNo,
        LocalDate from,
        LocalDate to
) {
}
