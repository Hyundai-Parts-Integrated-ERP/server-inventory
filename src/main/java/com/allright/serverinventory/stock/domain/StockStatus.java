package com.allright.serverinventory.stock.domain;

public enum StockStatus {
    NORMAL,
    LOW,    // 현재고 < 안전재고
    OUT;    // 현재고 0

    // safetyStock이 null이면 LOW 판정은 하지 않음
    public static StockStatus of(int currentQuantity, Integer safetyStock) {
        if (currentQuantity == 0) {
            return OUT;
        }
        if (safetyStock != null && currentQuantity < safetyStock) {
            return LOW;
        }
        return NORMAL;
    }
}
