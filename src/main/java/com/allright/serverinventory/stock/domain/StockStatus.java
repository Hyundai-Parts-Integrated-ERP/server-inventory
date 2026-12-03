package com.allright.serverinventory.stock.domain;

public enum StockStatus {
    NORMAL,
    LOW,    // 현재고 < 안전재고
    OUT,    // 현재고 0
    EXCESS; // 현재고 > 과잉 기준

    // safetyStock, excessThreshold가 null이면 해당 판정은 하지 않음
    public static StockStatus of(int currentQuantity, Integer safetyStock, Integer excessThreshold) {
        if (currentQuantity == 0) {
            return OUT;
        }
        if (safetyStock != null && currentQuantity < safetyStock) {
            return LOW;
        }
        if (excessThreshold != null && currentQuantity > excessThreshold) {
            return EXCESS;
        }
        return NORMAL;
    }
}
