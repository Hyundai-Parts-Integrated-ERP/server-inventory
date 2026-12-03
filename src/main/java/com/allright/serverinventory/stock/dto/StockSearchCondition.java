package com.allright.serverinventory.stock.dto;

import com.allright.serverinventory.stock.domain.StockStatus;

import java.util.List;

// 재고 목록 필터. null이면 해당 조건으로 거르지 않음
public record StockSearchCondition(
        String keyword,
        List<String> warehouseCodes,
        StockStatus status
) {
}
