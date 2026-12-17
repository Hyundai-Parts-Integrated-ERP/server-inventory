package com.allright.serverinventory.stock.event;

import java.util.List;

// 현재고가 줄어든 처리 한 건. 커밋 뒤 재고 부족 알림 판단에 씀
public record StockDecreasedEvent(
        String performedBy,
        String traceId,
        List<Line> lines
) {

    // beforeQuantity, afterQuantity는 현재고. movementId는 알림 중복 방지 키에 씀
    public record Line(
            String sku,
            String warehouseCode,
            int beforeQuantity,
            int afterQuantity,
            Integer safetyStockOverride,
            Long movementId
    ) {
    }
}
