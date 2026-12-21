package com.allright.serverinventory.stock.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "재고 KPI")
public record StockSummaryResponse(
        @Schema(description = "재고 행이 있는 고유 SKU 수", example = "40")
        int totalSku,

        @Schema(description = "재고 부족(LOW) 행이 하나라도 있는 고유 SKU 수", example = "4")
        int lowStockCount,

        @Schema(description = "재고 없음(OUT) 행이 하나라도 있는 고유 SKU 수", example = "3")
        int outOfStockCount,

        @Schema(description = "최근 7일 재고 조정 건수", example = "2")
        long adjustmentCountLast7Days
) {
}
